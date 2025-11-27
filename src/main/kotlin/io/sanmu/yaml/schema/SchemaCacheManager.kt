package io.sanmu.pytest.yaml.schema

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.databind.SerializationFeature
import com.intellij.openapi.diagnostic.Logger
import com.intellij.openapi.project.Project
import java.io.File

/**
 * 管理Schema文件的磁盘缓存。
 *
 * 这是一个 Kotlin `object` (单例)，提供了一组静态方法来处理项目 `.idea` 目录下的缓存文件。
 * 主要负责将生成的 [JsonNode] Schema对象写入JSON文件，以及在需要时从中读取。
 */
object SchemaCacheManager {

    private val LOG = Logger.getInstance(SchemaCacheManager::class.java)

    // 缓存目录的名称，位于 .idea/ 目录下
    private const val CACHE_DIR_NAME = ".pytest-yaml-cache"
    // 缓存的基础Schema文件名
    internal const val BASE_SCHEMA_FILE = "base_schema.json"
    // 缓存的最终（合并后）Schema文件名
    internal const val FINAL_SCHEMA_FILE = "pytest-yaml.json"

    private val jsonMapper = ObjectMapper().enable(SerializationFeature.INDENT_OUTPUT)

    /**
     * 获取或创建当前项目的缓存目录。
     * @param project 当前项目。
     * @return 缓存目录的 [File] 对象。
     */
    private fun getCacheDir(project: Project): File {
        // 通常，插件的缓存应存储在 system-path/plugins/ 中，但为了方便调试和查看，这里暂时存储在 .idea/ 目录下。
        val ideaDir = File(project.basePath, ".idea")
        val cacheDir = File(ideaDir, CACHE_DIR_NAME)
        if (!cacheDir.exists()) {
            cacheDir.mkdirs()
        }
        return cacheDir
    }

    /**
     * 将一个 [JsonNode] Schema对象序列化为JSON并保存到缓存文件。
     * @param project 当前项目。
     * @param fileName 要保存的文件名（例如 [BASE_SCHEMA_FILE] 或 [FINAL_SCHEMA_FILE]）。
     * @param schema 要保存的 [JsonNode] 对象。
     */
    fun saveSchema(project: Project, fileName: String, schema: JsonNode) {
        val cacheFile = File(getCacheDir(project), fileName)
        try {
            jsonMapper.writeValue(cacheFile, schema)
            LOG.info("Schema saved to disk cache: ${cacheFile.absolutePath}")
        } catch (e: Exception) {
            LOG.error("Failed to save schema to disk cache: ${cacheFile.absolutePath}", e)
        }
    }

    /**
     * 从缓存文件中加载并反序列化一个 [JsonNode] Schema对象。
     * @param project 当前项目。
     * @param fileName 要加载的文件名。
     * @return 如果加载和解析成功，则返回 [JsonNode] 对象；否则返回 `null`。
     */
    fun loadSchema(project: Project, fileName: String): JsonNode? {
        val cacheFile = File(getCacheDir(project), fileName)
        if (!cacheFile.exists() || !cacheFile.isFile || !cacheFile.canRead()) {
            LOG.info("Schema cache file not found, will be generated: ${cacheFile.absolutePath}")
            return null
        }
        return try {
            val schema = jsonMapper.readTree(cacheFile)
            LOG.info("Loaded schema from disk cache: ${cacheFile.absolutePath}")
            schema
        } catch (e: Exception) {
            LOG.error("Failed to load schema from disk cache: ${cacheFile.absolutePath}", e)
            null
        }
    }

    /**
     * 递归删除整个缓存目录，以清除项目的所有Schema缓存。
     * @param project 当前项目。
     */
    fun clearCache(project: Project) {
        val cacheDir = getCacheDir(project)
        if (cacheDir.exists()) {
            if (cacheDir.deleteRecursively()) {
                LOG.info("Cleared schema cache for project: ${project.name} at ${cacheDir.absolutePath}")
            } else {
                LOG.warn("Failed to clear schema cache for project: ${project.name} at ${cacheDir.absolutePath}")
            }
        }
    }
}
