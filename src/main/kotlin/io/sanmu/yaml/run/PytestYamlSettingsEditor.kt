package io.sanmu.pytest.yaml.run

import com.jetbrains.python.testing.PyAbstractTestSettingsEditor
import com.jetbrains.python.testing.PyTestSharedForm

/**
 * Pytest-Yaml 测试运行配置的设置编辑器。
 *
 * 此类继承自 [PyAbstractTestSettingsEditor]，并直接使用 [PyTestSharedForm.create]
 * 来提供一个标准的、通用的 Python 测试运行配置UI界面。
 * 这样可以复用PyCharm内置的UI组件，如解释器选择、工作目录、环境变量等设置，
 * 简化了开发，并保持了与PyCharm原生测试配置的一致性。
 *
 * @param configuration 当前正在编辑的 [PytestYamlRunConfiguration] 实例。
 */
class PytestYamlSettingsEditor(configuration: PytestYamlRunConfiguration) :
    PyAbstractTestSettingsEditor(PyTestSharedForm.create(configuration))