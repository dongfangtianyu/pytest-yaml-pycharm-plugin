package io.sanmu.pytest.yaml.run

import com.intellij.execution.Executor
import com.intellij.execution.configurations.*
import com.intellij.execution.runners.ExecutionEnvironment
import com.intellij.openapi.options.SettingsEditor
import com.intellij.openapi.project.Project
import com.jetbrains.python.testing.PyAbstractTestConfiguration
import org.jdom.Element

/**
 * Pytest-Yaml 插件的自定义运行配置类。
 *
 * 继承自 [PyAbstractTestConfiguration]，利用 Python 插件的通用测试配置框架。
 *此类负责定义一个“运行配置”实例的所有行为和数据，例如在UI上显示的设置、执行测试的逻辑等。
 */
class PytestYamlRunConfiguration(
    project: Project,
    factory: PytestYamlRunConfigurationTypeFactory
) : PyAbstractTestConfiguration(project, factory) {

    // 注意：测试目标（例如YAML文件路径）现在存储在基类 PyAbstractTestConfiguration 的 'target' 属性中。
    // 我们通过在PytestYamlRunConfiguration.target.target 获得被执行文件的路径。
    // 因此，不再需要一个本地的 'yamlFilePath' 字段。

    /**
     * 创建并返回此运行配置的执行逻辑状态。
     * @param executor 执行器（例如 "Run" 或 "Debug"）。
     * @param environment 执行环境，包含了所有执行所需的信息。
     * @return 一个 [RunProfileState] 实例，它知道如何实际启动和运行测试进程。
     */
    override fun getState(executor: Executor, environment: ExecutionEnvironment): RunProfileState {
        return PytestYamlCommandLineState(environment, this)
    }

    /**
     * 创建并返回此运行配置的设置编辑器UI。
     * 当用户编辑一个运行配置时，此编辑器中的UI组件会被显示出来。
     */
    override fun createConfigurationEditor(): SettingsEditor<PyAbstractTestConfiguration> {
        return PytestYamlSettingsEditor(this)
    }

    /**
     * 从持久化存储（.idea/workspace.xml中的XML元素）中读取配置。
     * 注意：我们依赖基类来处理其自身属性（如 'target'）的读写。
     */
    override fun readExternal(element: Element) {
        super.readExternal(element)
    }

    /**
     * 将当前配置写入持久化存储（.idea/workspace.xml中的XML元素）。
     * 注意：我们依赖基类来处理其自身属性（如 'target'）的写操作。
     */
    override fun writeExternal(element: Element) {
        super.writeExternal(element)
    }

    /**
     * 指示此测试框架是否基于ID进行测试。
     * 返回 `false` 因为我们是基于文件路径来运行测试，而不是像 pytest 那样有复杂的节点ID。
     */
    override fun isIdTestBased(): Boolean = false

    /**
     * 检查是否支持新的测试UI。
     * 暂时返回 `false` 以使用经过充分测试的传统UI，避免兼容性问题。
     */
    override fun isNewUiSupported(): Boolean = false

    /**
     * 获取此运行配置的工作目录。
     * 如果用户没有在配置中明确设置工作目录，则默认使用项目根目录。
     */
    override fun getWorkingDirectory(): String? {
        val wd = super.getWorkingDirectory()
        // 如果从基类获取到的工作目录为空或null，则使用项目的基础路径作为备选。
        if (wd.isNullOrEmpty()) {
            return project.basePath ?: wd
        }
        return wd
    }
}
