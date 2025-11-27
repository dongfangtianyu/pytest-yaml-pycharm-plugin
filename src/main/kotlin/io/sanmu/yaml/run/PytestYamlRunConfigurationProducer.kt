package io.sanmu.pytest.yaml.run

import com.intellij.execution.actions.ConfigurationContext
import com.intellij.execution.actions.LazyRunConfigurationProducer
import com.intellij.execution.configurations.ConfigurationFactory
import com.intellij.openapi.util.Ref
import com.intellij.psi.PsiElement
import io.sanmu.pytest.yaml.settings.PytestYamlSettings
import org.jetbrains.yaml.psi.YAMLFile
import java.nio.file.FileSystems
import java.nio.file.Paths

/**
 * 运行配置的“生产者”(Producer)，负责根据上下文（例如，在YAML文件上右键）自动创建或复用运行配置。
 *
 * - 当用户在某个文件或方法上右键点击“Run”时，Producers 会判断是否能为当前上下文创建一个运行配置。
 * - 当IDE启动时，它也会用 Producer 来判断哪些已有的运行配置可以被当前打开的编辑器复用（例如，在文件旁边显示一个绿色的“运行”按钮）。
 *
 * 继承自 [LazyRunConfigurationProducer]，以优化性能，仅在需要时才创建配置实例。
 */
class PytestYamlRunConfigurationProducer : LazyRunConfigurationProducer<PytestYamlRunConfiguration>() {

    /**
     * 返回此 Producer 使用的配置工厂（Factory）。
     * 这个工厂知道如何创建 [PytestYamlRunConfiguration] 的实例。
     */
    override fun getConfigurationFactory(): ConfigurationFactory {
        return PytestYamlRunConfigurationType.getInstance().configurationFactories.first()
    }

    /**
     * 根据当前上下文（例如用户光标所在位置）设置一个新的运行配置。
     *
     * @param configuration 一个新的、空白的运行配置实例，需要被填充。
     * @param context 当前的上下文信息，包含了如当前文件、项目等信息。
     * @param sourceElement 一个引用，用于指明这个配置是“从哪个PSI元素创建的”。
     * @return 如果成功从上下文中创建了配置，则返回 `true`，否则返回 `false`。
     */
    override fun setupConfigurationFromContext(
        configuration: PytestYamlRunConfiguration,
        context: ConfigurationContext,
        sourceElement: Ref<PsiElement>
    ): Boolean {
        val yamlFile = getYamlFileFromContext(context) ?: return false

        // 配置基本信息
        sourceElement.set(yamlFile)
        configuration.name = yamlFile.name
        configuration.target.target = yamlFile.virtualFile.path
        return true
    }

    /**
     * 判断一个已有的运行配置是否“属于”当前上下文。
     *
     * 例如，如果用户正在查看 `test_A.yaml` 文件，而一个已有的运行配置的目标也是 `test_A.yaml`，
     * 那么此方法应返回 `true`。这使得IDE可以重用该配置，而不是创建一个新的。
     *
     * @param configuration 一个已有的运行配置实例。
     * @param context 当前的上下文。
     * @return 如果该配置与当前上下文匹配，则返回 `true`。
     */
    override fun isConfigurationFromContext(
        configuration: PytestYamlRunConfiguration,
        context: ConfigurationContext
    ): Boolean {
        val yamlFile = getYamlFileFromContext(context) ?: return false

        // 比较已有配置的 'target' 路径和当前上下文中的文件路径是否一致。
        // 注意：configuration.target 是一个 ConfigurationTarget 对象，我们需要访问其内部的 .target 属性来获取字符串路径。
        return configuration.target.target == yamlFile.virtualFile.path
    }

    /**
     * 从上下文中提取一个符合条件的YAML文件。
     * 这是一个辅助函数，用于减少 `setupConfigurationFromContext` 和 `isConfigurationFromContext` 中的重复代码。
     *
     * @param context 当前上下文。
     * @return 如果找到了一个有效的YAML文件，则返回其 [YAMLFile] 实例，否则返回 `null`。
     */
    private fun getYamlFileFromContext(context: ConfigurationContext): YAMLFile? {
        val psiFile = context.psiLocation?.containingFile
        if (psiFile !is YAMLFile) {
            return null
        }

        // 从项目设置中获取文件名的匹配模式
        val settings = PytestYamlSettings.getInstance(context.project)
        val matcher = FileSystems.getDefault().getPathMatcher("glob:" + settings.filePattern)

        // 检查文件名是否符合插件设置中定义的模式
        if (matcher.matches(Paths.get(psiFile.name))) {
            return psiFile
        }

        return null
    }
}
