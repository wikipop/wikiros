package io.github.wikipop.wikiros.project

import com.intellij.openapi.ui.TextFieldWithBrowseButton
import com.intellij.testFramework.HeavyPlatformTestCase
import com.intellij.testFramework.PlatformTestUtil
import com.intellij.ui.UiInterceptors
import com.intellij.util.ui.UIUtil
import java.nio.file.Path

class SetUpWorkspaceDialogTest : HeavyPlatformTestCase() {
    fun `test suggests a workspace next to the project`() {
        var suggested: String? = null
        UiInterceptors.register(object : UiInterceptors.UiInterceptor<SetUpWorkspaceDialog>(SetUpWorkspaceDialog::class.java) {
            override fun doIntercept(dialog: SetUpWorkspaceDialog) {
                // a headless dialog has no window to look the field up in
                suggested = UIUtil.findComponentOfType(dialog.createCenterPanel(), TextFieldWithBrowseButton::class.java)?.text
                dialog.doCancelAction()
            }
        })
        val directory = createTempDir("robot").toPath().toRealPath()
        val project = PlatformTestUtil.loadAndOpenProject(directory, testRootDisposable)
        SetUpWorkspaceDialog.show(project)
        assertEquals(directory.resolveSibling("${directory.fileName}_ws"), suggested?.let(Path::of))
    }
}
