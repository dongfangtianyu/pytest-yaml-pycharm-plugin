package io.sanmu.pytest.yaml.schema

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.databind.node.ObjectNode
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory
import com.intellij.openapi.diagnostic.Logger
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.testFramework.LightVirtualFile
import com.jetbrains.jsonSchema.extension.JsonSchemaFileProvider
import com.jetbrains.jsonSchema.extension.JsonSchemaProviderFactory
import com.jetbrains.jsonSchema.extension.SchemaType
import io.sanmu.pytest.yaml.IPythonUtil
import io.sanmu.pytest.yaml.PytestYamlBundle
import io.sanmu.pytest.yaml.PythonUtil
import io.sanmu.pytest.yaml.settings.PytestYamlSettings
import java.io.File
import java.nio.file.FileSystems
import java.nio.file.Files
import java.nio.file.Paths
import java.util.concurrent.ConcurrentHashMap

/**
 * Schema提供者工厂，通过在 plugin.xml 中注册，告诉IDE这个插件可以提供JSON Schema。
 */
class PytestYamlSchemaProviderFactory : JsonSchemaProviderFactory {
    override fun getProviders(project: Project): List<JsonSchemaFileProvider> {
        // 为当前项目创建一个Schema提供者实例
        return listOf(
            PytestYamlSchemaFileProvider(project, PythonUtil), // 注入单例 PythonUtil
            PytestYamlUserSchemaMetaProvider(project)
        )
    }
}

/**
 * 核心的Schema提供者类，负责判断文件是否适用Schema以及提供Schema文件的具体位置。
 *
 * 此类处理从Python环境获取基础Schema、根据用户设置合并自定义Schema以及缓存最终Schema的复杂逻辑。
 *
 * @param project 当前项目实例。
 * @param pythonUtil 一个实现了 IPythonUtil 接口的对象，用于与Python环境交互。
 */
class PytestYamlSchemaFileProvider(
    private val project: Project,
    private val pythonUtil: IPythonUtil
) : JsonSchemaFileProvider {

    companion object {
        private val LOG = Logger.getInstance(PytestYamlSchemaFileProvider::class.java)
        private val jsonMapper = ObjectMapper()
        private val yamlMapper = ObjectMapper(YAMLFactory())
        // pytest-yaml-sanmu 库中基础Schema的文件名
        private const val PYTEST_YAML_BASE_SCHEMA_FILE = "yaml_case.schema.yaml"
    }

    // 项目级别的缓存，存储最新的Python SDK路径和userSchemaPath，用于判断缓存是否失效
    // 注意：这里的缓存不是SchemaCacheManager的File-based缓存，而是内存中的状态记录
    private val projectCacheState = ConcurrentHashMap<Project, CacheState>()
    private data class CacheState(val pythonSdkPath: String?, val userSchemaPath: String?)


    /**
     * 判断给定的 [VirtualFile] 是否应该应用此Schema。
     *
     * @param file 当前被IDE检查的文件。
     * @return 如果文件扩展名为 `.yaml` 或 `.yml` 且文件名符合用户在设置中定义的glob模式，则返回 `true`。
     */
    override fun isAvailable(file: VirtualFile): Boolean {
        val extension = file.extension?.lowercase()
        if (extension != "yaml" && extension != "yml") {
            return false
        }

        val settings = PytestYamlSettings.getInstance(project)
        val filePattern = settings.filePattern
        if (filePattern.isBlank()) {
            LOG.info("Schema file pattern is blank, no schema provided for any file.")
            return false
        }

        return try {
            val matcher = FileSystems.getDefault().getPathMatcher("glob:$filePattern")
            val matches = matcher.matches(Paths.get(file.name))
            if (matches) {
                LOG.debug("File ${file.name} matches pattern '$filePattern', schema provider is available.")
            }
            matches
        } catch (e: Exception) {
            LOG.warn("Settings contains an invalid file pattern: '$filePattern'. Error: ${e.message}", e)
            false
        }
    }

    /**
     * 返回在IDE中显示的Schema名称。
     */
    override fun getName(): String {
        return PytestYamlBundle.message("schema.provider.name")
    }

    /**
     * 获取Schema文件的 [VirtualFile] 对象。
     * 这是最关键的逻辑：
     * 1. 优先检查并从磁盘缓存加载最终Schema。
     * 2. 若无缓存或缓存失效，则从Python环境获取 `pytest-yaml-sanmu` 基础Schema。
     * 3. 根据用户配置的 `userSchemaPath` 合并自定义Schema（文件或目录）。
     * 4. 将最终Schema缓存到磁盘。
     * 5. 将最终Schema内容转换为 [LightVirtualFile] 返回给IDE。
     *
     * @return 最终Schema的 [VirtualFile]，如果获取或生成失败则返回 `null`。
     */
    override fun getSchemaFile(): VirtualFile? {
        val settings = PytestYamlSettings.getInstance(project)
        val currentUserSchemaPath = settings.userSchemaPath
        val currentPythonSdkPath = pythonUtil.getPythonSdk(project)?.homePath
        val previousCacheState = projectCacheState[project]

        if (currentPythonSdkPath != previousCacheState?.pythonSdkPath || currentUserSchemaPath != previousCacheState?.userSchemaPath) {
            LOG.info("Schema cache invalidated due to SDK or user schema path change.")
            SchemaCacheManager.clearCache(project)
            projectCacheState[project] = CacheState(currentPythonSdkPath, currentUserSchemaPath)
        }

        SchemaCacheManager.loadSchema(project, SchemaCacheManager.FINAL_SCHEMA_FILE)?.let { cachedFinalSchema ->
            LOG.info("Loaded final schema from disk cache.")
            return createVirtualFile(jsonMapper.writeValueAsString(cachedFinalSchema), SchemaCacheManager.FINAL_SCHEMA_FILE)
        }

        val baseSchemaNode = getBasePytestYamlSanmuSchema()

        val finalSchemaNode = if (currentUserSchemaPath.isNullOrBlank()) {
            LOG.info("userSchemaPath is blank, using base pytest-yaml-sanmu schema.")
            baseSchemaNode
        } else {
            val userPathFile = File(currentUserSchemaPath)
            val absoluteUserPath = if (userPathFile.isAbsolute) userPathFile else File(project.basePath ?: "", currentUserSchemaPath)

            when {
                !Files.exists(absoluteUserPath.toPath()) -> {
                    LOG.warn("userSchemaPath '${absoluteUserPath.path}' does not exist, falling back to base schema.")
                    baseSchemaNode
                }
                Files.isRegularFile(absoluteUserPath.toPath()) -> {
                    LOG.info("userSchemaPath points to a file: '${absoluteUserPath.path}'. Merging with base schema.")
                    mergeSchemasFromFile(baseSchemaNode, absoluteUserPath)
                }
                Files.isDirectory(absoluteUserPath.toPath()) -> {
                    LOG.info("userSchemaPath points to a directory: '${absoluteUserPath.path}'. Merging wrapped schemas with base schema.")
                    mergeSchemasFromDirectory(baseSchemaNode, absoluteUserPath)
                }
                else -> {
                    LOG.warn("userSchemaPath '${absoluteUserPath.path}' is neither a file nor a directory, falling back to base schema.")
                    baseSchemaNode
                }
            }
        }

        SchemaCacheManager.saveSchema(project, SchemaCacheManager.FINAL_SCHEMA_FILE, finalSchemaNode)
        return createVirtualFile(jsonMapper.writeValueAsString(finalSchemaNode), SchemaCacheManager.FINAL_SCHEMA_FILE)
    }

    /**
     * 获取 `pytest-yaml-sanmu` 库中定义的基础Schema。
     * 此方法会尝试从磁盘缓存加载，如果缓存不存在，则通过执行Python命令在Python环境中查找并解析Schema文件。
     *
     * @return 基础Schema的 [JsonNode] 表示，如果获取失败则返回一个空的 [ObjectNode]。
     */
    private fun getBasePytestYamlSanmuSchema(): JsonNode {
        SchemaCacheManager.loadSchema(project, SchemaCacheManager.BASE_SCHEMA_FILE)?.let {
            LOG.info("Loaded base pytest-yaml-sanmu schema from disk cache.")
            return it
        }

        LOG.info("Fetching base pytest-yaml-sanmu schema from Python environment.")
        val pythonPackagePath = pythonUtil.executePythonCommand(
            project,
            listOf("-c", "import os; import pytest_yaml; print(os.path.dirname(pytest_yaml.__file__))"),
            project.basePath?.let { File(it) }
        )

        if (pythonPackagePath.isNullOrBlank()) {
            // 降级为 INFO，因为这通常意味着用户未安装该依赖，这是正常情况
            LOG.warn("Could not find pytest-yaml-sanmu installation path. Schema support will be disabled for base library.")
            return jsonMapper.createObjectNode().also { SchemaCacheManager.saveSchema(project, SchemaCacheManager.BASE_SCHEMA_FILE, it) }
        }

        val baseSchemaFile = File(pythonPackagePath, PYTEST_YAML_BASE_SCHEMA_FILE)
        if (!Files.exists(baseSchemaFile.toPath()) || !Files.isRegularFile(baseSchemaFile.toPath())) {
            LOG.warn("Base pytest-yaml-sanmu schema file not found at: '${baseSchemaFile.path}'. Using empty base schema.")
            return jsonMapper.createObjectNode().also { SchemaCacheManager.saveSchema(project, SchemaCacheManager.BASE_SCHEMA_FILE, it) }
        }

        return try {
            val baseSchemaContent = Files.readString(baseSchemaFile.toPath())
            yamlMapper.readTree(baseSchemaContent).also { SchemaCacheManager.saveSchema(project, SchemaCacheManager.BASE_SCHEMA_FILE, it) }
        } catch (e: Exception) {
            LOG.error("Failed to parse base pytest-yaml-sanmu schema from '${baseSchemaFile.path}'. Using empty base schema.", e)
            jsonMapper.createObjectNode().also { SchemaCacheManager.saveSchema(project, SchemaCacheManager.BASE_SCHEMA_FILE, it) }
        }
    }

    /**
     * 将用户提供的文件Schema合并到基础Schema中。
     * 主要用于高级模式，用户可以提供一个覆盖或扩展基础Schema的单个文件。
     * @param baseSchema 原始的基础Schema [JsonNode]。
     * @param userSchemaFile 用户提供的Schema文件 [File]。
     * @return 合并后的 [JsonNode]，如果合并失败则返回原始基础Schema。
     */
    private fun mergeSchemasFromFile(baseSchema: JsonNode, userSchemaFile: File): JsonNode {
        val userSchemaNode: JsonNode = try {
            val content = Files.readString(userSchemaFile.toPath())
            if (userSchemaFile.extension.lowercase() == "json") jsonMapper.readTree(content) else yamlMapper.readTree(content)
        } catch (e: Exception) {
            LOG.error("Failed to parse user schema file '${userSchemaFile.path}'. Using base schema only.", e)
            return baseSchema
        }

        val mutableBaseSchema = baseSchema.deepCopy<JsonNode>() as ObjectNode
        val propertiesNode = mutableBaseSchema.at("/properties/steps/items/properties") as? ObjectNode
            ?: mutableBaseSchema.putObject("properties").putObject("steps").putObject("items").putObject("properties")

        if (userSchemaNode.isObject) {
            val fieldNames = userSchemaNode.fieldNames()
            while (fieldNames.hasNext()) {
                val fieldName = fieldNames.next()
                propertiesNode.set<JsonNode>(fieldName, userSchemaNode.get(fieldName))
            }
        } else {
            LOG.warn("User schema file '${userSchemaFile.path}' is not an object, cannot merge. Using base schema only.")
            return baseSchema
        }
        return mutableBaseSchema
    }

    /**
     * 将用户提供的目录中的多个Schema文件合并到基础Schema中。
     * 通常用于便捷模式，用户可以在一个目录下放置多个小的Schema定义文件。
     * 这些Schema文件会被合并成一个 `anyOf` 结构，添加到基础Schema的指定位置。
     * @param baseSchema 原始的基础Schema [JsonNode]。
     * @param userSchemaDir 用户提供的Schema目录 [File]。
     * @return 合并后的 [JsonNode]，如果合并失败或目录中无有效Schema文件则返回原始基础Schema。
     */
    private fun mergeSchemasFromDirectory(baseSchema: JsonNode, userSchemaDir: File): JsonNode {
        val anyOfArray = jsonMapper.createArrayNode()
        Files.walk(userSchemaDir.toPath(), 1)
            .filter { Files.isRegularFile(it) && (it.toString().endsWith(".json") || it.toString().endsWith(".yaml") || it.toString().endsWith(".yml")) }
            .forEach { file ->
                try {
                    val content = Files.readString(file)
                    val schemaContentNode = if (file.toFile().extension.lowercase() == "json") jsonMapper.readTree(content) else yamlMapper.readTree(content)
                    anyOfArray.add(schemaContentNode)
                } catch (e: Exception) {
                    LOG.error("Failed to parse schema file '${file}' in directory '${userSchemaDir}'. Skipping.", e)
                }
            }

        val mutableBaseSchema = baseSchema.deepCopy<JsonNode>() as ObjectNode
        val itemsNode = mutableBaseSchema.at("/properties/steps/items") as? ObjectNode
            ?: mutableBaseSchema.putObject("properties").putObject("steps").putObject("items")

        if (anyOfArray.size() > 0) {
            itemsNode.set<JsonNode>("anyOf", anyOfArray)
        } else {
            LOG.warn("No valid schema files found in directory '${userSchemaDir}'. Using base schema only.")
        }
        return mutableBaseSchema
    }

    private fun createVirtualFile(jsonString: String, name: String): VirtualFile = LightVirtualFile(name, jsonString)

    override fun getSchemaType(): SchemaType = SchemaType.userSchema
}