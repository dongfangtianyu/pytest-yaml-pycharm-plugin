package io.sanmu.pytest.yaml.run

import com.intellij.execution.configurations.ConfigurationTypeUtil
import com.intellij.execution.configurations.ConfigurationTypeBase
import io.sanmu.pytest.yaml.PytestYamlBundle
import io.sanmu.pytest.yaml.icons.PytestYamlIcons


/**
 * YAML测试运行配置类型。
 * 实现了 ConfigurationType 接口，定义了在IDE中创建和管理运行配置的类型。
 */
class PytestYamlRunConfigurationType : ConfigurationTypeBase(
    "PYTEST_YAML_RUN_CONFIGURATION", // id
    PytestYamlBundle.message("config.type.name"), // display name
    PytestYamlBundle.message("config.type.description"), // description
    PytestYamlIcons.RunConfig
) {
    init {
        addFactory(PytestYamlRunConfigurationTypeFactory(this))
    }

    companion object {
        fun getInstance(): PytestYamlRunConfigurationType =
            ConfigurationTypeUtil.findConfigurationType(PytestYamlRunConfigurationType::class.java)
    }
}
