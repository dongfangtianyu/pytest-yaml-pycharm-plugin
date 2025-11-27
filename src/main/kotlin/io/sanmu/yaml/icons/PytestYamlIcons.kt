package io.sanmu.pytest.yaml.icons

import com.intellij.openapi.util.IconLoader

/**
 * 插件图标的集中管理对象。
 * 使用 IconLoader 来安全地加载 /resources/icons/ 目录下的 SVG 图标。
 */
object PytestYamlIcons {
    /**
     * Pytest-YAML 文件类型或运行配置的主图标 (16x16)。
     * @JvmField 注解是为了优化 Java 代码调用时的性能。
     */
    @JvmField
    val RunConfig = IconLoader.getIcon("/icons/yaml_test.svg", javaClass)
}
