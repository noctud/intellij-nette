package dev.noctud.nette.template

import com.intellij.openapi.progress.ProgressManager
import com.intellij.psi.PsiElement
import com.intellij.psi.util.PsiTreeUtil
import com.jetbrains.php.lang.psi.elements.*
import com.jetbrains.php.lang.psi.elements.Function as PhpFunction
import dev.noctud.nette.ext.assignments

/**
 * Works out the file paths a PHP expression builds, as far as the code tells them: string literals,
 * `__DIR__`, dirname(), joining with `.`, constants, and the values variables and properties are given.
 */
object PathExpressions {

    /** At most this many paths are told apart, more than real code gives one expression. */
    private const val MAX_PATHS = 16

    private val UNKNOWN = listOf(KnownPath.UNKNOWN)

    /**
     * The paths the expression can build: more than one when a constant is defined in more places, or a
     * variable or property is given more values. Never empty, a path nothing is known of is [KnownPath.UNKNOWN].
     */
    fun evaluate(expression: PsiElement?): List<KnownPath> = Evaluation().evaluate(expression)

    private class Evaluation {

        /** The values being worked out, so that a value that refers to itself stops instead of going round. */
        private val following = HashSet<PsiElement>()

        /** The values worked out, so that a value used many times is worked out once. */
        private val followed = HashMap<PsiElement, List<KnownPath>>()

        fun evaluate(expression: PsiElement?): List<KnownPath> {
            return when (expression) {
                is StringLiteralExpression -> literal(expression)
                is ConcatenationExpression -> join(evaluate(expression.leftOperand), evaluate(expression.rightOperand))
                is ParenthesizedExpression -> evaluate(expression.argument)
                is ConstantReference -> constant(expression)
                is ClassConstantReference -> follow(listOfNotNull((expression.resolve() as? Field)?.defaultValue))
                is FieldReference -> field(expression)
                is Variable -> variable(expression)
                is MethodReference -> UNKNOWN
                is FunctionReference -> if (expression.name.equals("dirname", true)) dirname(expression) else UNKNOWN
                else -> UNKNOWN
            }
        }

        /** The paths of values defined elsewhere: of constants, properties and variables. */
        private fun follow(values: Collection<PsiElement>): List<KnownPath> {
            return values.flatMap { value ->
                ProgressManager.checkCanceled()
                followed[value] ?: when {
                    following.add(value) -> try {
                        evaluate(value).also { followed[value] = it }
                    } finally {
                        following.remove(value)
                    }
                    else -> UNKNOWN
                }
            }.distinctPaths()
        }

        /** The paths an assignment gives: of its value, or how they end for `.=`. */
        private fun assigned(assignment: AssignmentExpression): List<KnownPath> {
            val value = assignment.value ?: return UNKNOWN
            if (assignment !is SelfAssignmentExpression) return follow(listOf(value))
            return when (assignment.operation?.text) {
                ".=" -> join(UNKNOWN, follow(listOf(value)))
                "??=" -> follow(listOf(value))
                else -> UNKNOWN
            }
        }

        private fun join(left: List<KnownPath>, right: List<KnownPath>): List<KnownPath> {
            return left.flatMap { start -> right.map { end -> start + end } }.distinctPaths()
        }

        /** The text of the string, with the variables in "{$dir}/menu.latte" worked out too. */
        private fun literal(literal: StringLiteralExpression): List<KnownPath> {
            if (literal.children.none { it is Variable }) return listOf(KnownPath(literal.contents, true))

            var paths = listOf(KnownPath("", true))
            var part = literal.firstChild?.nextSibling
            while (part != null && part != literal.lastChild) {
                paths = join(paths, if (part is Variable) interpolated(part) else listOf(KnownPath(part.text, true)))
                part = part.nextSibling
            }
            return paths
        }

        /** `$dir` or `{$dir}` stand for the variable, `{$this->dir}` for the expression in the braces. */
        private fun interpolated(part: Variable): List<KnownPath> {
            if (!part.name.isNullOrEmpty()) return variable(part)
            return evaluate(PsiTreeUtil.getChildOfType(part, PhpExpression::class.java))
        }

        private fun constant(reference: ConstantReference): List<KnownPath> {
            val file = reference.containingFile?.originalFile?.virtualFile
            return when (reference.name?.uppercase()) {
                "__DIR__" -> listOf(file?.parent?.let { KnownPath(it.path, true) } ?: KnownPath.UNKNOWN)
                "__FILE__" -> listOf(file?.let { KnownPath(it.path, true) } ?: KnownPath.UNKNOWN)
                "DIRECTORY_SEPARATOR" -> listOf(KnownPath("/", true))
                else -> follow(reference.multiResolve(false).mapNotNull { (it.element as? Constant)?.value })
            }
        }

        /** The default value of the property and the values its class assigns to it. */
        private fun field(reference: FieldReference): List<KnownPath> {
            val field = reference.resolve() as? Field ?: return UNKNOWN
            val phpClass = field.containingClass ?: return UNKNOWN
            val assignments = PsiTreeUtil.findChildrenOfType(phpClass, AssignmentExpression::class.java)
                .filter { (it.variable as? FieldReference)?.name == field.name }

            return (follow(listOfNotNull(field.defaultValue)) + assignments.flatMap(::assigned)).distinctPaths()
        }

        /** The values the variable is assigned, and the default value of the parameter it is. */
        private fun variable(variable: Variable): List<KnownPath> {
            val function = PsiTreeUtil.getParentOfType(variable, PhpFunction::class.java)
            val default = function?.parameters?.firstOrNull { it.name == variable.name }?.defaultValue

            return (follow(listOfNotNull(default)) + variable.assignments().flatMap(::assigned)).distinctPaths()
        }

        private fun dirname(call: FunctionReference): List<KnownPath> {
            val parameters = call.parameters
            val levels = parameters.getOrNull(1)?.let { it.text.toIntOrNull() ?: return UNKNOWN } ?: 1

            return evaluate(parameters.firstOrNull()).map { path ->
                var parent = path
                for (level in 1..levels) {
                    val next = parent.parent()
                    if (next == parent) break
                    parent = next
                }
                parent
            }.distinctPaths()
        }

        /** The paths, each once, leaving out the unknown one when others tell something, as `null` before a value is set does. */
        private fun List<KnownPath>.distinctPaths(): List<KnownPath> {
            val paths = distinct().filter { it != KnownPath.UNKNOWN }.take(MAX_PATHS)
            return paths.ifEmpty { UNKNOWN }
        }
    }
}
