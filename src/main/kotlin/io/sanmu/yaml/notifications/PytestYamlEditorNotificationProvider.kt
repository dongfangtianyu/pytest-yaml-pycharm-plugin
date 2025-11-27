package io.sanmu.pytest.yaml.notifications

import com.intellij.ide.util.PropertiesComponent
import com.intellij.openapi.fileEditor.FileEditor
import com.intellij.openapi.project.DumbAware
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.Key
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.ui.EditorNotificationPanel
import com.intellij.ui.EditorNotificationProvider
import com.intellij.ui.EditorNotifications
import io.sanmu.pytest.yaml.PytestYamlBundle
import io.sanmu.pytest.yaml.PythonUtil
import io.sanmu.pytest.yaml.schema.SchemaCacheManager
import io.sanmu.pytest.yaml.settings.PytestYamlSettings
import java.awt.Color
import java.nio.file.FileSystems
import java.nio.file.Paths
import java.util.function.Function
import javax.swing.JComponent

/**
 * 编辑器通知提供者。
 * 当打开符合条件的 YAML 文件且检测到缺失依赖库时，在编辑器顶部显示提示横幅。
 */
class PytestYamlEditorNotificationProvider : EditorNotificationProvider, DumbAware {

    companion object {
        private val KEY = Key.create<JComponent>("PytestYamlMissingDependencyNotification")
        private const val REQUIRED_MODULE_IMPORT_NAME = "pytest_yaml"
        private const val REQUIRED_PACKAGE_INSTALL_NAME = "pytest-yaml-sanmu"
        private const val IGNORE_NOTIFICATION_UNTIL_KEY = "pytest.yaml.notification.ignore.until"
    }

    override fun collectNotificationData(
        project: Project,
        file: VirtualFile
    ): Function<in FileEditor, out JComponent?>? {
        // 0. 检查用户是否已选择“忽略”
        val properties = PropertiesComponent.getInstance(project)
        val ignoreUntil = properties.getLong(IGNORE_NOTIFICATION_UNTIL_KEY, 0L)
        if (System.currentTimeMillis() < ignoreUntil) {
            return null
        }

        // 1. 检查是否为 YAML 文件
        val extension = file.extension?.lowercase()
        if (extension != "yaml" && extension != "yml") {
            return null
        }

        // 2. 检查是否符合文件匹配模式
        val settings = PytestYamlSettings.getInstance(project)
        val filePattern = settings.filePattern
        if (filePattern.isBlank()) return null

        try {
            val matcher = FileSystems.getDefault().getPathMatcher("glob:$filePattern")
            if (!matcher.matches(Paths.get(file.name))) {
                return null
            }
        } catch (e: Exception) {
            return null
        }

        // 3. 检查 Python 环境是否已安装必要模块
        // 注意：collectNotificationData 在后台线程运行，因此执行耗时检查是安全的
        if (PythonUtil.isModuleInstalled(project, REQUIRED_MODULE_IMPORT_NAME)) {
            return null
        }

        // 4. 如果缺失，返回创建 Banner 的函数
        return Function { _ ->
            createNotificationPanel(project, file)
        }
    }

    private fun createNotificationPanel(project: Project, file: VirtualFile): EditorNotificationPanel {
        val panel = EditorNotificationPanel(Color.decode("#FFF9C4"), EditorNotificationPanel.Status.Warning)
        panel.text = PytestYamlBundle.message("notification.missing.dependency.text", REQUIRED_PACKAGE_INSTALL_NAME)
        
        // Action: 安装
        panel.createActionLabel(PytestYamlBundle.message("notification.install.action", REQUIRED_PACKAGE_INSTALL_NAME)) {
            // 点击安装后的动作，使用后台任务执行安装，避免阻塞 EDT 导致 IDE 假死
            object : com.intellij.openapi.progress.Task.Backgroundable(
                project,
                PytestYamlBundle.message("notification.installing.progress.title", REQUIRED_PACKAGE_INSTALL_NAME),
                true // 可取消
            ) {
                var success = false

                override fun run(indicator: com.intellij.openapi.progress.ProgressIndicator) {
                    success = PythonUtil.installModule(project, REQUIRED_PACKAGE_INSTALL_NAME, indicator)
                }

                override fun onSuccess() {
                    if (success) {
                        // 1. 安装成功后，必须清除 Schema 磁盘缓存
                        SchemaCacheManager.clearCache(project)

                        // 2. 重新刷新编辑器的通知状态（横幅会自动消失）
                        EditorNotifications.getInstance(project).updateNotifications(file)

                        // 使用 Notification 发出安装成功提示
                        com.intellij.notification.NotificationGroupManager.getInstance()
                            .getNotificationGroup("PyTestYAML Notifications")
                            .createNotification(
                                PytestYamlBundle.message("notification.install.success.title"),
                                PytestYamlBundle.message("notification.install.success.message", REQUIRED_PACKAGE_INSTALL_NAME),
                                com.intellij.notification.NotificationType.INFORMATION
                            )
                            .notify(project)
                    } else {
                        com.intellij.notification.NotificationGroupManager.getInstance()
                            .getNotificationGroup("PyTestYAML Notifications")
                            .createNotification(
                                PytestYamlBundle.message("notification.install.failed.title"),
                                PytestYamlBundle.message("notification.install.failed.message", REQUIRED_PACKAGE_INSTALL_NAME),
                                com.intellij.notification.NotificationType.ERROR
                            )
                            .notify(project)
                    }
                }
            }.queue()
        }
        
        // Action: 忽略
        panel.createActionLabel(PytestYamlBundle.message("notification.ignore.action")) {
            val weekInMillis = 7 * 24 * 60 * 60 * 1000L
            val ignoreUntil = System.currentTimeMillis() + weekInMillis
            
            // 将忽略的时间戳保存到项目级别的持久化存储中
            PropertiesComponent.getInstance(project).setValue(IGNORE_NOTIFICATION_UNTIL_KEY, ignoreUntil.toString())
            
            // 立即更新所有通知，使横幅消失
            EditorNotifications.getInstance(project).updateAllNotifications()
        }
        
        return panel
    }
}
