package io.github.wikipop.wikiros.project

import com.intellij.ide.util.gotoByName.GotoActionModel
import com.intellij.ide.util.gotoByName.MatchMode
import com.intellij.openapi.actionSystem.ActionManager
import com.intellij.psi.codeStyle.NameUtil
import com.intellij.testFramework.HeavyPlatformTestCase

class ActionSearchTest : HeavyPlatformTestCase() {
    fun `test every action is found by the word catkin`() {
        val model = GotoActionModel(project, null, null)
        val matcher = NameUtil.buildMatcher("*catkin").build()
        val actions = ActionManager.getInstance()
        // A group without a name only keeps actions together
        val ids = actions.getActionIdList("wikiros.").filter { actions.getAction(it).templateText != null }
        assertNotEmpty(ids)
        assertEmpty(ids.filter { model.actionMatches("catkin", matcher, actions.getAction(it)) == MatchMode.NONE })
    }
}
