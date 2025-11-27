package io.sanmu.pytest.yaml.run

import com.intellij.execution.lineMarker.ExecutorAction
import com.intellij.execution.lineMarker.RunLineMarkerContributor
import com.intellij.icons.AllIcons
import com.intellij.psi.PsiElement
import io.sanmu.pytest.yaml.settings.PytestYamlSettings
import org.jetbrains.yaml.psi.YAMLFile
import org.jetbrains.yaml.psi.YAMLKeyValue
import java.nio.file.FileSystems
import java.nio.file.Paths

class PytestYamlRunLineMarkerContributor : RunLineMarkerContributor() {
    override fun getInfo(element: PsiElement): Info? {
        // Performance optimization: RunLineMarkerContributor should only return info for leaf elements.
        // We check if the current element is the 'key' of a YAMLKeyValue.
        val keyValue = element.parent as? YAMLKeyValue ?: return null
        if (keyValue.key != element) return null

        // Only show on the "name" key
        if (keyValue.keyText != "name") return null

        // Check if it's a YAML file
        val psiFile = keyValue.containingFile
        if (psiFile !is YAMLFile) return null

        // Check file pattern
        val project = element.project
        val settings = PytestYamlSettings.getInstance(project)
        val matcher = FileSystems.getDefault().getPathMatcher("glob:" + settings.filePattern)

        if (!matcher.matches(Paths.get(psiFile.name))) {
            return null
        }

        // Get available run actions (Run, Debug, etc.)
        val actions = ExecutorAction.getActions(0)
        return Info(
            AllIcons.RunConfigurations.TestState.Run,
            actions
        ) { "Run '${psiFile.name}'" }
    }
}