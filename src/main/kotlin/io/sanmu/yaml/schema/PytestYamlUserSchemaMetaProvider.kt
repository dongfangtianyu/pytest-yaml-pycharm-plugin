package io.sanmu.pytest.yaml.schema

import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.testFramework.LightVirtualFile
import com.jetbrains.jsonSchema.extension.JsonSchemaFileProvider
import com.jetbrains.jsonSchema.extension.SchemaType
import io.sanmu.pytest.yaml.PytestYamlBundle
import io.sanmu.pytest.yaml.settings.PytestYamlSettings
import java.io.File
import java.nio.file.Files
import java.nio.file.Paths

/**
 * 为用户自定义的 "步骤(step) schema" 文件提供一个 "元Schema" (Meta-Schema)。
 *
 * "元Schema" 是一种用于描述和验证其他Schema文件结构的Schema。
 * 在这里，它的作用是为用户在 `userSchemaPath` 设置中引用的自定义Schema文件（例如 `database.yaml`）
 * 提供智能提示和结构验证，确保用户编写的步骤Schema文件本身是合法的。
 */
class PytestYamlUserSchemaMetaProvider(private val project: Project) : JsonSchemaFileProvider {

    companion object {
        // 元Schema的虚拟文件名
        const val META_SCHEMA_FILE_NAME = "user_step_meta_schema.json"
        // 元Schema的具体内容。它定义了一个合法的用户步骤Schema文件应该具备的结构。
        val META_SCHEMA_CONTENT = """
            {
              "${'$'}schema": "https://json-schema.org/draft/2020-12/schema",
              "title": "Pytest-Yaml 用户步骤Schema元数据",
              "description": "用于定义 pytest-yaml-sanmu 测试步骤的单个Schema文件的元Schema。",
              "type": "object",
              "properties": {
                "type": {
                  "type": "string",
                  "enum": ["object"],
                  "description": "步骤Schema的根类型，必须是 'object'。"
                },
                "properties": {
                  "type": "object",
                  "description": "定义步骤的属性。每个键都应该是一个步骤名称（例如 'database'），其值是定义该步骤参数的JSON Schema片段。"
                },
                "required": {
                  "type": "array",
                  "items": { "type": "string" },
                  "description": "一个字符串数组，列出了此步骤所必需的属性名称。"
                }
              },
              "required": ["type", "properties", "required"],
              "additionalProperties": true
            }
        """.trimIndent()
    }

    /**
     * 返回此Schema提供者在UI上显示的名称。
     */
    override fun getName(): String = PytestYamlBundle.message("schema.meta.provider.name")

    /**
     * 定义Schema的类型。
     * [SchemaType.userSchema] 表示这是一个由用户或插件定义的Schema。
     */
    override fun getSchemaType(): SchemaType = SchemaType.userSchema

    /**
     * 获取元Schema的虚拟文件。
     * 使用 [LightVirtualFile] 从内存中的字符串常量动态创建一个文件。
     */
    override fun getSchemaFile(): VirtualFile {
        return LightVirtualFile(META_SCHEMA_FILE_NAME, META_SCHEMA_CONTENT)
    }

    /**
     * 判断此元Schema是否适用于给定的文件。
     *
     * 如果一个文件是YAML或JSON格式，并且它的路径与 `userSchemaPath` 设置相关
     * （即，它就是 `userSchemaPath` 指向的文件，或位于 `userSchemaPath` 指向的目录中），
     * 那么此元Schema就应该被应用到该文件上。
     *
     * @param file IDE正在检查的文件。
     * @return 如果适用，则返回 `true`。
     */
    override fun isAvailable(file: VirtualFile): Boolean {
        // 1. 检查文件扩展名
        val extension = file.extension?.lowercase()
        if (extension != "yaml" && extension != "yml" && extension != "json") {
            return false
        }

        // 2. 检查文件的路径是否与 userSchemaPath 设置相关
        val settings = PytestYamlSettings.getInstance(project)
        val userSchemaPathSetting = settings.userSchemaPath ?: return false

        val userPathFile = File(userSchemaPathSetting)
        val absoluteUserPath = if (userPathFile.isAbsolute) userPathFile else File(project.basePath ?: "", userSchemaPathSetting)

        if (!Files.exists(absoluteUserPath.toPath())) {
            return false // userSchemaPath 设置指向一个不存在的路径
        }

        return try {
            val filePath = Paths.get(file.path)
            val absoluteUserNioPath = absoluteUserPath.toPath()

            if (Files.isRegularFile(absoluteUserNioPath)) {
                // `userSchemaPath` 直接指向一个文件
                filePath == absoluteUserNioPath
            } else if (Files.isDirectory(absoluteUserNioPath)) {
                // `userSchemaPath` 指向一个目录，检查当前文件是否位于该目录下
                filePath.startsWith(absoluteUserNioPath) && Files.isRegularFile(filePath)
            } else {
                false
            }
        } catch (e: Exception) {
            // 路径匹配或转换时可能发生异常
            false
        }
    }
}
