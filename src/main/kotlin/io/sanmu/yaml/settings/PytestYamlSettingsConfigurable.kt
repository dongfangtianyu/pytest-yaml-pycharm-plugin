package io.sanmu.pytest.yaml.settings

import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory
import com.intellij.openapi.options.Configurable
import com.intellij.openapi.project.Project
import com.intellij.openapi.fileChooser.FileChooserDescriptorFactory
import com.intellij.openapi.ui.TextFieldWithBrowseButton
import com.intellij.ui.components.JBLabel
import com.intellij.util.ui.FormBuilder
import io.sanmu.pytest.yaml.PytestYamlBundle
import java.awt.Color
import java.awt.Font
import javax.swing.JComponent
import javax.swing.JPanel
import javax.swing.JTextField
import javax.swing.event.DocumentEvent
import javax.swing.event.DocumentListener
import java.nio.file.Files
import java.nio.file.Path

/**
 * 插件设置的可配置组件。
 * 实现了 [Configurable] 接口，用于在IntelliJ IDEA的“设置/偏好设置”中显示和编辑插件的配置。
 */
class PytestYamlSettingsConfigurable(private val project: Project) : Configurable {

    // --- UI 组件 ---
    private val filePatternField = JTextField()
    private val userSchemaPathField = TextFieldWithBrowseButton()
    private val descriptionLabel = JBLabel(PytestYamlBundle.message("settings.user.schema.path.description"))
    private val validationMessageLabel = JBLabel()

    // --- 解析器实例 ---
    // 将 ObjectMapper 实例作为类成员，避免在验证逻辑中重复创建，以提高性能。
    private val jsonMapper = ObjectMapper()
    private val yamlMapper = ObjectMapper(YAMLFactory())

    /**
     * 创建并返回用于显示和编辑设置的UI组件。
     */
    override fun createComponent(): JComponent {
        descriptionLabel.font = descriptionLabel.font.deriveFont(Font.PLAIN, 11f)

        // 为 userSchemaPathField 添加文件/目录选择器
        val userSchemaPathChooserDescriptor = FileChooserDescriptorFactory.createSingleFileOrFolderDescriptor()
        userSchemaPathChooserDescriptor.title = PytestYamlBundle.message("settings.user.schema.path.label")
        userSchemaPathChooserDescriptor.description = PytestYamlBundle.message("settings.user.schema.path.description.dialog")

        userSchemaPathField.addBrowseFolderListener(
            project,
            userSchemaPathChooserDescriptor
        )

        // 添加 DocumentListener 进行实时路径校验
        userSchemaPathField.textField.document.addDocumentListener(object : DocumentListener {
            override fun insertUpdate(e: DocumentEvent?) = validateUserSchemaPath()
            override fun removeUpdate(e: DocumentEvent?) = validateUserSchemaPath()
            override fun changedUpdate(e: DocumentEvent?) = validateUserSchemaPath()
        })

        // 添加清除缓存按钮
        val clearCacheButton = javax.swing.JButton(PytestYamlBundle.message("settings.clear.cache.button"))
        clearCacheButton.addActionListener {
            io.sanmu.pytest.yaml.schema.SchemaCacheManager.clearCache(project)
            com.intellij.openapi.ui.Messages.showInfoMessage(
                project,
                PytestYamlBundle.message("settings.clear.cache.success.message"),
                PytestYamlBundle.message("settings.clear.cache.success.title")
            )
        }

        // 使用 FormBuilder 构建设置界面的布局
        return FormBuilder.createFormBuilder()
            .addLabeledComponent(PytestYamlBundle.message("settings.file.pattern.label"), filePatternField)
            .addLabeledComponent(PytestYamlBundle.message("settings.user.schema.path.label"), userSchemaPathField)
            .addComponentToRightColumn(descriptionLabel, 4) // 说明文字与输入框有一定间距
            .addComponentToRightColumn(validationMessageLabel, 4) // 验证消息与说明文字有一定间距
            .addComponent(clearCacheButton) // 添加清除缓存按钮
            .addComponentFillVertically(JPanel(), 0) // 填充剩余垂直空间
            .panel
    }

    /**
     * 检查设置是否已被用户修改。
     * @return 如果UI组件中的值与持久化设置中的值不同，则返回 `true`。
     */
    override fun isModified(): Boolean {
        val settings = PytestYamlSettings.getInstance(project)
        return filePatternField.text != settings.filePattern ||
                userSchemaPathField.text != (settings.userSchemaPath ?: "")
    }

    /**
     * 将UI组件中的当前设置应用（保存）到持久化设置中。
     */
    override fun apply() {
        val settings = PytestYamlSettings.getInstance(project)
        settings.filePattern = filePatternField.text
        settings.userSchemaPath = userSchemaPathField.text.trim().takeIf { it.isNotBlank() }
    }

    /**
     * 从持久化设置中加载值，并更新UI组件。
     */
    override fun reset() {
        val settings = PytestYamlSettings.getInstance(project)
        filePatternField.text = settings.filePattern
        userSchemaPathField.text = settings.userSchemaPath ?: ""
        validateUserSchemaPath() // 重置后也进行一次校验
    }

    /**
     * 返回此设置页面的显示名称。
     */
    override fun getDisplayName(): String {
        return PytestYamlBundle.message("settings.display.name")
    }

    /**
     * 执行用户Schema路径的实时校验。
     * 检查路径存在性、文件/目录类型以及内容的JSON/YAML可解析性，并更新UI反馈。
     */
    private fun validateUserSchemaPath() {
        val pathText = userSchemaPathField.text.trim()
        validationMessageLabel.text = ""
        validationMessageLabel.foreground = Color.BLACK

        if (pathText.isBlank()) {
            validationMessageLabel.text = "<html><i>${PytestYamlBundle.message("settings.validation.empty.path")}</i></html>"
            validationMessageLabel.foreground = Color.GRAY
            return
        }

        val path: Path = try {
            Path.of(pathText)
        } catch (e: java.nio.file.InvalidPathException) {
            e.message?.let { setValidationMessage(PytestYamlBundle.message("settings.validation.invalid.path.format", it), isError = true) }
            return
        }

        if (!Files.exists(path)) {
            setValidationMessage(PytestYamlBundle.message("settings.validation.path.not.exist"), isError = true)
            return
        }

        when {
            Files.isRegularFile(path) -> validateFile(path)
            Files.isDirectory(path) -> validateDirectory(path)
            else -> setValidationMessage(PytestYamlBundle.message("settings.validation.not.file.or.directory"), isError = true)
        }
    }

    /**
     * 验证指定文件路径的内容。
     */
    private fun validateFile(path: Path) {
        val content = try {
            Files.readString(path)
        } catch (e: Exception) {
            e.message?.let { setValidationMessage(PytestYamlBundle.message("settings.validation.file.read.error", it), isError = true) }
            return
        }

        if (tryParseJson(content)) {
            setValidationMessage(PytestYamlBundle.message("settings.validation.file.valid.json"), isError = false)
        } else if (tryParseYaml(content)) {
            setValidationMessage(PytestYamlBundle.message("settings.validation.file.valid.yaml"), isError = false)
        } else {
            setValidationMessage(PytestYamlBundle.message("settings.validation.file.parse.error"), isError = true)
        }
    }

    /**
     * 验证指定目录下的所有Schema文件。
     */
    private fun validateDirectory(path: Path) {
        if (!Files.isReadable(path)) {
            setValidationMessage(PytestYamlBundle.message("settings.validation.directory.not.readable"), isError = true)
            return
        }

        val errors = mutableListOf<String>()
        Files.walk(path, 1)
            .filter { Files.isRegularFile(it) && (it.toString().endsWith(".json") || it.toString().endsWith(".yaml") || it.toString().endsWith(".yml")) }
            .forEach { file ->
                val content = try {
                    Files.readString(file)
                } catch (e: Exception) {
                    errors.add("${file.fileName}: ${PytestYamlBundle.message("settings.validation.file.read.error.short")}")
                    return@forEach
                }

                if (!tryParseJson(content) && !tryParseYaml(content)) {
                    errors.add("${file.fileName}: ${PytestYamlBundle.message("settings.validation.file.parse.error.short")}")
                }
            }

        if (errors.isEmpty()) {
            setValidationMessage(PytestYamlBundle.message("settings.validation.directory.valid"), isError = false)
        } else {
            setValidationMessage(PytestYamlBundle.message("settings.validation.directory.invalid") + "<br>${errors.joinToString("<br>") { "- $it" }}", isError = true)
        }
    }

    /**
     * 尝试将字符串解析为JSON。
     */
    private fun tryParseJson(content: String): Boolean = try {
        jsonMapper.readTree(content)
        true
    } catch (e: Exception) {
        false
    }

    /**
     * 尝试将字符串解析为YAML。
     */
    private fun tryParseYaml(content: String): Boolean = try {
        yamlMapper.readTree(content)
        true
    } catch (e: Exception) {
        false
    }

    /**
     * 设置验证消息的辅助函数。
     */
    private fun setValidationMessage(message: String, isError: Boolean) {
        val color = if (isError) "red" else "green"
        validationMessageLabel.text = "<html><font color='$color'>$message</font></html>"
        validationMessageLabel.foreground = if (isError) Color.RED else Color.decode("#008000") // Dark green
    }
}
