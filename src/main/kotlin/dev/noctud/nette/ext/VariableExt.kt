package dev.noctud.nette.ext

import com.intellij.psi.util.PsiTreeUtil
import com.jetbrains.php.lang.psi.elements.AssignmentExpression
import com.jetbrains.php.lang.psi.elements.Variable
import com.jetbrains.php.lang.psi.elements.Function as PhpFunction

/** The assignments to this variable in the function or closure it is used in, `.=` and the like included. */
fun Variable.assignments(): List<AssignmentExpression> {
    val function = PsiTreeUtil.getParentOfType(this, PhpFunction::class.java) ?: return emptyList()
    return PsiTreeUtil.findChildrenOfType(function, AssignmentExpression::class.java)
        .filter { (it.variable as? Variable)?.name == name }
}
