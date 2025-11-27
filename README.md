# PyTest YAML for PyCharm

<p align="center">
  <img src="src/main/resources/META-INF/pluginIcon.svg" width="128" height="128" alt="PyTest YAML Plugin Icon"/>
</p>

<h1 align="center">PyTest YAML 插件</h1>

<p align="center">
  一款专为使用 <a href="https://pytest-yaml-doc.pages.dev/">pytest-yaml-sanmu</a> 进行测试用例设计和执行而开发的 PyCharm 插件，旨在将 YAML 格式的测试用例无缝集成到 JetBrains IDE 的工作流中，提供与原生代码测试相似的开发体验。
</p>


## ✨ 主要功能

*   **一键运行测试**
    *   在符合配置的 YAML 测试文件的 `name` 字段旁，提供一个绿色的运行图标（Gutter Icon），方便快速执行单个测试用例
    *   也支持通过右键菜单直接运行测试

*   **自定义运行配置**
    *   新增 "PyTest YAML" 运行/调试配置类型，允许你像管理普通 Python 测试一样，保存和自定义你的 YAML 测试（例如，配置环境变量、附加参数等）。

*   **强大的 Schema 支持**
    *   **自动补全与验证**: 为 YAML 测试文件提供强大的代码补全和实时格式验证，显著提升编写效率和准确性。
    *   **智能基础 Schema**: 自动从当前 Python 环境的 `pytest-yaml-sanmu` 库中加载基础 Schema。
    *   **自定义步骤 Schema**: 支持在插件设置中配置自定义的步骤（Steps）Schema 路径，实现项目级的关键字补全。

*   **智能依赖提醒**
    *   当插件在当前 Python 解释器中找不到 `pytest-yaml-sanmu` 依赖时，会在编辑器顶部显示一个友好的通知横幅。
    *   提供“**一键安装**”和“**一周内忽略**”选项，轻松管理项目环境。

*   **灵活的配置**
    *   在 `Settings/Preferences -> Tools -> PyTest YAML` 中，你可以：
        *   自定义插件生效的**文件匹配模式** (例如，`test_*.yaml` 或 `*_test.yml`)。
        *   指定你的**自定义步骤 Schema** 路径（支持文件或目录）。
        *   手动**清除 Schema 缓存**，以便在更新 Schema 后强制重新加载。

## 🚀 安装

> 暂只支持 Pycharm 2025.2.4+

#### 方式一：通过 JetBrains Marketplace (推荐)
1.  打开 `Settings/Preferences -> Plugins`。
2.  切换到 `Marketplace` 标签页。
3.  搜索 "PyTest YAML" 并点击 `Install`。

#### 方式二：手动安装
1.  从本项目的 [Release 页面](https://github.com/) 下载最新的 `.zip` 安装包。
2.  打开 `Settings/Preferences -> Plugins`。
3.  点击齿轮图标 ⚙️，选择 `Install Plugin from Disk...`，然后选中下载的 `.zip` 文件。
4.  重启 IDE。

## 🛠️ 使用与配置

1.  **配置解释器**: 确保你的项目已经配置了正确的 Python 解释器。
2.  **安装依赖**: 确保你的 Python 环境中已安装 `pytest-yaml-sanmu`。如果未安装，插件会在你打开 YAML 文件时提示你安装。
3.  **插件设置** (可选):
    *   前往 `Settings/Preferences -> Tools -> PyTest YAML`。
    *   **File Pattern**: 设置你用来命名测试文件的 glob 模式。
    *   **Steps Schema Path**: （可选）设置你自定义的步骤 Schema 文件或目录的路径，以获得更精确的代码补全。
4.  **开始测试**: 打开你的 YAML 测试文件，点击 `name` 字段旁边的运行图标即可！

## 🏗️ 从源码构建

1.  克隆本仓库到本地：
    ```bash
    git clone https://github.com/dongfangtianyu/pytest-yaml-pycharm-plugin.git
    ```
2.  使用项目根目录的 `gradlew` 脚本进行构建：
    ```bash
    # For macOS/Linux
    ./gradlew buildPlugin
    
    # For Windows
    .\gradlew.bat buildPlugin
    ```
3.  构建产物（可安装的 `.zip` 包）会生成在 `build/distributions/` 目录下。

## 📄 开源许可

本项目基于 [Apache 2.0](LICENSE) 许可。
