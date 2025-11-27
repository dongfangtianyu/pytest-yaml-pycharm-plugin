package io.sanmu.pytest.yaml.settings

import com.intellij.openapi.components.PersistentStateComponent
import com.intellij.openapi.components.Service
import com.intellij.openapi.components.State
import com.intellij.openapi.components.Storage
import com.intellij.openapi.project.Project
import com.intellij.util.xmlb.XmlSerializerUtil

/**
 * 插件的持久化设置类（项目级别）。
 * 使用 @State 注解定义了设置的名称和存储位置。
 * name: 设置的唯一名称，用于标识此组件。
 * storages: 定义设置将存储在哪个文件中。这里存储在每个项目的 .idea/pytest_yaml.xml 文件中。
 */
@Service(Service.Level.PROJECT)
@State(
    name = "io.sanmu.pytest.yaml.settings.PytestYamlSettings",
    storages = [Storage("pytest_yaml.xml")]
)
class PytestYamlSettings : PersistentStateComponent<PytestYamlSettings> {

    /**
     * 文件匹配模式，用于识别哪些YAML文件应该应用本插件的Schema。
     * 默认值为 "test_*.yaml"。
     */
    var filePattern: String = "test_*.yaml"
    /**
     * 用户自定义的JSON Schema文件路径。
     * 如果用户未指定，则为null，此时插件会使用内置的默认Schema。
     */
    var schemaFile: String? = null
    /**
     * 用户自定义的Steps Schema路径，可以是一个文件或目录。
     * 如果用户未指定，则为null。
     */
    var userSchemaPath: String? = null

    /**
     * 返回当前设置对象的状态，用于持久化。
     */
    override fun getState(): PytestYamlSettings {
        return this
    }

    /**
     * 从持久化状态加载设置。
     * XmlSerializerUtil.copyBean 会将加载的状态复制到当前对象中。
     */
    override fun loadState(state: PytestYamlSettings) {
        XmlSerializerUtil.copyBean(state, this)
    }

    companion object {
        /**
         * 获取指定项目的 PytestYamlSettings 实例。
         * 这是访问项目级别设置的推荐方式。
         */
        fun getInstance(project: Project): PytestYamlSettings {
            return project.getService(PytestYamlSettings::class.java)
        }
    }
}
