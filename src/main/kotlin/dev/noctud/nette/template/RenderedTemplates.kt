package dev.noctud.nette.template

import com.intellij.openapi.project.Project
import com.intellij.openapi.util.io.FileUtil
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.PsiElement
import com.intellij.psi.search.FilenameIndex
import com.intellij.psi.search.GlobalSearchScope
import com.intellij.psi.util.PsiTreeUtil
import com.jetbrains.php.lang.psi.elements.FieldReference
import com.jetbrains.php.lang.psi.elements.Method
import com.jetbrains.php.lang.psi.elements.MethodReference
import com.jetbrains.php.lang.psi.elements.Variable
import dev.noctud.nette.ext.assignments
import dev.noctud.nette.ext.distanceTo

/**
 * Finds the templates a method gives a template by hand, `$this->template->setFile(...)` or
 * `$this->getTemplate()->render(...)`, with the path worked out from the code.
 */
object RenderedTemplates {

    private val FILE_METHODS = setOf("render", "renderToString", "setFile")

    private val TEMPLATE_GETTERS = setOf("getTemplate", "createTemplate")

    /** The templates the method renders or sets on any template, the way render methods of controls do. */
    fun find(method: Method): List<VirtualFile> {
        return find(method, FILE_METHODS) { isTemplate(it) }
    }

    /**
     * The templates the method sets as the file of its own template, `$this->template->setFile(...)`.
     * A template it makes for something else, an e-mail or a component, is not the one it renders.
     */
    fun findOwn(method: Method): List<VirtualFile> {
        return find(method, setOf("setFile")) { isOwnTemplate(it) }
    }

    private fun find(method: Method, methodNames: Set<String>, isTemplate: (PsiElement?) -> Boolean): List<VirtualFile> {
        val dir = method.containingFile?.originalFile?.virtualFile?.parent ?: return emptyList()

        return PsiTreeUtil.findChildrenOfType(method, MethodReference::class.java)
            .filter { it.name in methodNames && isTemplate(it.classReference) }
            .mapNotNull { it.parameters.firstOrNull() }
            .flatMap { PathExpressions.evaluate(it) }
            .flatMap { find(it, dir, method.project) }
            .distinct()
    }

    /** Whether the expression is a template: `->template`, `->getTemplate()`, `->createTemplate()` or a variable holding one. */
    private fun isTemplate(expression: PsiElement?, followVariables: Boolean = true): Boolean {
        return when (expression) {
            is FieldReference -> expression.name == "template"
            is MethodReference -> expression.name in TEMPLATE_GETTERS
            is Variable -> followVariables && expression.assignments().any { isTemplate(it.value, false) }
            else -> false
        }
    }

    /** Whether the expression is the template of `$this`: `$this->template`, `$this->getTemplate()` or a variable holding it. */
    private fun isOwnTemplate(expression: PsiElement?, followVariables: Boolean = true): Boolean {
        return when (expression) {
            is FieldReference -> expression.name == "template" && expression.classReference.isThis()
            is MethodReference -> expression.name == "getTemplate" && expression.classReference.isThis()
            is Variable -> followVariables && expression.assignments().any { isOwnTemplate(it.value, false) }
            else -> false
        }
    }

    private fun PsiElement?.isThis(): Boolean = this is Variable && name == "this"

    /**
     * The file at the path. When there is none, as when the path is only known by how it ends, or it was
     * set up for a server, the files whose path ends the same way that are nearest to [dir]. The ending
     * must name a directory too, a file name alone could be anywhere.
     */
    private fun find(path: KnownPath, dir: VirtualFile, project: Project): List<VirtualFile> {
        if (path.complete && FileUtil.isAbsolute(path.text)) {
            val file = dir.fileSystem.findFileByPath(FileUtil.toCanonicalPath(path.text))
            if (file != null && !file.isDirectory) return listOf(file)
        }

        // The first name may go on before what is known: `$prefix . 'Menu/default.latte'` can be AdminMenu/default.latte
        val names = path.text.split('/', '\\').drop(if (path.complete) 0 else 1)

        val segments = ArrayDeque<String>()
        for (name in names) {
            when (name) {
                "", "." -> {}
                ".." -> segments.removeLastOrNull()
                else -> segments.addLast(name)
            }
        }
        if (segments.size < 2) return emptyList()

        val ending = segments.joinToString("/", prefix = "/")
        val files = FilenameIndex.getVirtualFilesByName(segments.last(), true, GlobalSearchScope.projectScope(project))
            .filter { it.path.endsWith(ending) }
            .associateWith { it.distanceTo(dir) }

        val nearest = files.values.minOrNull() ?: return emptyList()
        return files.filterValues { it == nearest }.keys.toList()
    }
}
