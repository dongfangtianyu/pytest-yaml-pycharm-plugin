package io.sanmu.pytest.yaml.run

import com.intellij.execution.configurations.ConfigurationType
import com.intellij.openapi.project.Project
import com.intellij.openapi.projectRoots.Sdk
import com.jetbrains.python.testing.PyAbstractTestFactory
import com.jetbrains.python.testing.PythonTestConfigurationType
import io.sanmu.pytest.yaml.PytestYamlBundle
import io.sanmu.pytest.yaml.icons.PytestYamlIcons
import javax.swing.Icon

/**
 * YAML 测试运行配置的工厂类 (Factory)。
 * 负责创建 [PytestYamlRunConfiguration] 的实例。
 *
 * 实现细节：
 * 为了复用 [PyAbstractTestConfiguration] 的标准UI和功能，此类继承自 [PyAbstractTestFactory]。
 * 构造时，我们向父类传递一个官方的 [PythonTestConfigurationType] 实例以满足其类型要求。
 * 然后，通过重写 [getType] 方法返回我们自己的 [PytestYamlRunConfigurationType]，
 * 从而确保IDE在保存和加载配置时能正确地将其与我们的自定义类型关联，解决了重启后配置变为 "Unknown" 的问题。
 */
class PytestYamlRunConfigurationTypeFactory(private val myCustomType: ConfigurationType) :
    PyAbstractTestFactory<PytestYamlRunConfiguration>(createPythonTestConfigurationType()) {

    companion object {
        const val id = "pytest-yaml"

        /**
         * 使用反射创建 [PythonTestConfigurationType] 的实例。
         *
         * 原因：
         * 我们继承自 [PyAbstractTestFactory]，它要求构造函数传入一个 [PythonTestConfigurationType] 实例。
         * 通常我们会调用 [PythonTestConfigurationType.getInstance()]。
         * 但是，此工厂是在我们的 [PytestYamlRunConfigurationType] 初始化期间创建的。
         * 调用 [getInstance] 会触发 IDE 扫描所有配置类型扩展（包括我们的），
         * 这会导致我们的类型在尚未完成初始化时被再次请求，从而引发 "Cyclic extension initialization" 异常。
         *
         * 通过反射直接创建实例，我们绕过了 IDE 的扩展点查找机制，避免了循环依赖。
         * 虽然这个实例不是 IDE 管理的单例，但它仅用于满足父类构造函数的类型检查，
         * 实际的类型逻辑通过我们重写的 [getType] 方法由 [myCustomType] 处理。
         */
        private fun createPythonTestConfigurationType(): PythonTestConfigurationType {
            try {
                val clazz = PythonTestConfigurationType::class.java
                val constructor = clazz.getDeclaredConstructor()
                constructor.isAccessible = true
                return constructor.newInstance()
            } catch (e: Exception) {
                // 这是一个极其罕见的情况（例如构造函数签名变了），如果发生，我们无法继续。
                throw RuntimeException("Failed to create instance of PythonTestConfigurationType to satisfy PyAbstractTestFactory requirement.", e)
            }
        }
    }

    /**
     * 当用户在 "Run/Debug Configurations" 对话框中点击 "+" 并选择我们的配置类型时，
     * IDE会调用此方法来创建一个新的、默认的配置实例。
     */
    override fun createTemplateConfiguration(project: Project) = PytestYamlRunConfiguration(project, this)

    /**
     * 返回此工厂的唯一ID。
     */
    override fun getId(): String {
        return PytestYamlRunConfigurationTypeFactory.id
    }

    /**
     * 返回此工厂应该在UI中显示的图标。
     * 这会覆盖父类或默认的图标，确保每个配置项都显示我们自己的图标。
     */
    override fun getIcon(): Icon {
        return PytestYamlIcons.RunConfig
    }

    /**
     * 返回在UI上显示的配置名称。
     */
    override fun getName(): String {
        return PytestYamlBundle.message("config.factory.name")
    }

    /**
     * 重写此方法，返回我们自定义的 ConfigurationType。
     * 这是确保IDE能够正确识别和持久化此运行配置的关键。
     */
    override fun getType(): ConfigurationType {
        return myCustomType
    }

    /**
     * 指示此测试配置是否只支持运行测试类。
     * 对于我们基于文件的测试器，应返回 `false`。
     */
    override fun onlyClassesAreSupported(sdk: Sdk): Boolean = false
}
