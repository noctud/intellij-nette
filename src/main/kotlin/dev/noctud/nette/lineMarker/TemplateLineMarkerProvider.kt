package dev.noctud.nette.lineMarker

import com.intellij.codeInsight.daemon.RelatedItemLineMarkerInfo
import com.intellij.codeInsight.daemon.RelatedItemLineMarkerProvider
import com.intellij.codeInsight.navigation.NavigationGutterIconBuilder
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiManager
import com.jetbrains.php.lang.psi.elements.Method
import com.jetbrains.php.lang.psi.elements.PhpClass
import dev.noctud.nette.ext.*
import dev.noctud.nette.icons.NetteIcons
import dev.noctud.nette.template.PresenterTemplates
import dev.noctud.nette.template.RenderedTemplates
import javax.swing.Icon

/**
 * Puts a template icon next to the methods that render a template. In presenters on the render method
 * of a view, or on the action method when the view has no render method. In controls on the render
 * methods that give the template its file.
 */
class TemplateLineMarkerProvider : RelatedItemLineMarkerProvider() {

    override fun getName(): String = "Nette template"

    override fun getIcon(): Icon = NetteIcons.TEMPLATE

    override fun collectNavigationMarkers(element: PsiElement, result: MutableCollection<in RelatedItemLineMarkerInfo<*>>) {
        val method = element.parent as? Method ?: return
        if (method.nameIdentifier != element) return
        if (method.name != "render" && !method.isRender() && !method.isAction()) return

        val phpClass = method.containingClass ?: return
        val files = when {
            phpClass.isPresenter() -> presenterTemplates(phpClass, method)
            phpClass.isControl() && !method.isAction() -> RenderedTemplates.find(method)
            else -> return
        }

        val psiManager = PsiManager.getInstance(element.project)
        val templates = files.mapNotNull { psiManager.findFile(it) }
        if (templates.isEmpty()) return

        val tooltip = templates.singleOrNull()?.let { "Navigate to template ${it.parent?.name}/${it.name}" }
            ?: "Navigate to templates"

        val marker = NavigationGutterIconBuilder.create(NetteIcons.TEMPLATE)
            .setTargets(templates)
            .setTooltipText(tooltip)
            .createLineMarkerInfo(element)

        result.add(marker)
    }

    /**
     * The template Nette finds for the view by convention, and the one its action or render method sets
     * with setFile(). Both, as the code may set the file only sometimes, on AJAX requests say.
     */
    private fun presenterTemplates(presenter: PhpClass, method: Method): List<VirtualFile> {
        if (method.name == "render") return emptyList()

        val view = method.name.removePrefix(if (method.isAction()) "action" else "render")
        val render = presenter.findMethodByName("render$view")
        if (method.isAction() && render != null) return emptyList()

        val action = presenter.findMethodByName("action$view")
        val setInCode = listOfNotNull(action, render).flatMap { RenderedTemplates.findOwn(it) }
        val byConvention = if (presenter.isAbstract) emptyList() else PresenterTemplates.find(presenter, method.asActionName())

        return (byConvention + setInCode).distinct()
    }
}
