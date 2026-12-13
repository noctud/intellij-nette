package dev.noctud.nette.lineMarker

import com.intellij.codeInsight.daemon.LineMarkerInfo
import com.intellij.codeInsight.daemon.RelatedItemLineMarkerInfo
import com.intellij.psi.PsiFile
import dev.noctud.nette.BaseNetteTestCase
import dev.noctud.nette.icons.NetteIcons

class TemplateLineMarkerProviderTest : BaseNetteTestCase() {

    /** Template markers in the presenter, as method name to the paths of the templates it leads to. */
    private fun templateMarkers(presenterPath: String, code: String): Map<String, String> {
        val presenter = myFixture.addFileToProject(presenterPath, code)
        myFixture.configureFromExistingVirtualFile(presenter.virtualFile)

        return myFixture.findAllGutters()
            .filterIsInstance<LineMarkerInfo.LineMarkerGutterIconRenderer<*>>()
            .filter { it.icon == NetteIcons.TEMPLATE }
            .associate { renderer ->
                val info = renderer.lineMarkerInfo as RelatedItemLineMarkerInfo<*>
                val targets = info.createGotoRelatedItems().map { (it.element as PsiFile).virtualFile.path.substringAfter("/src/") }
                info.element!!.text to targets.sorted().joinToString(", ")
            }
    }

    private fun presenter(vararg methods: String): String {
        return """
            <?php
            namespace App\UI\Product;
            use Nette\Application\UI\Presenter;
            class ProductPresenter extends Presenter {
                ${methods.joinToString("\n                ") { "public function $it(): void {}" }}
            }
        """.trimIndent()
    }

    fun testTemplateNextToPresenter() {
        myFixture.addFileToProject("app/UI/Product/edit.latte", "")

        val markers = templateMarkers("app/UI/Product/ProductPresenter.php", presenter("renderEdit"))

        assertEquals(mapOf("renderEdit" to "app/UI/Product/edit.latte"), markers)
    }

    fun testTemplateInTemplatesDirectory() {
        myFixture.addFileToProject("app/Presenters/templates/Product/edit.latte", "")

        val markers = templateMarkers("app/Presenters/ProductPresenter.php", presenter("renderEdit"))

        assertEquals(mapOf("renderEdit" to "app/Presenters/templates/Product/edit.latte"), markers)
    }

    fun testTemplateInTemplatesDirectoryOneLevelUp() {
        myFixture.addFileToProject("app/Admin/templates/Product/edit.latte", "")

        val markers = templateMarkers("app/Admin/Presenters/ProductPresenter.php", presenter("renderEdit"))

        assertEquals(mapOf("renderEdit" to "app/Admin/templates/Product/edit.latte"), markers)
    }

    fun testFlatTemplateInTemplatesDirectory() {
        myFixture.addFileToProject("app/Presenters/templates/Product.edit.latte", "")

        val markers = templateMarkers("app/Presenters/ProductPresenter.php", presenter("renderEdit"))

        assertEquals(mapOf("renderEdit" to "app/Presenters/templates/Product.edit.latte"), markers)
    }

    fun testDirectoryTemplateWinsOverFlatTemplate() {
        myFixture.addFileToProject("app/Presenters/templates/Product/edit.latte", "")
        myFixture.addFileToProject("app/Presenters/templates/Product.edit.latte", "")

        val markers = templateMarkers("app/Presenters/ProductPresenter.php", presenter("renderEdit"))

        assertEquals(mapOf("renderEdit" to "app/Presenters/templates/Product/edit.latte"), markers)
    }

    fun testTemplatesDirectoryDisablesTemplateNextToPresenter() {
        myFixture.addFileToProject("app/Presenters/templates/Home/default.latte", "")
        myFixture.addFileToProject("app/Presenters/edit.latte", "")

        val markers = templateMarkers("app/Presenters/ProductPresenter.php", presenter("renderEdit"))

        assertEmpty(markers.keys)
    }

    fun testTemplateInDirectoryNamedAfterPresenter() {
        myFixture.addFileToProject("app/Module/Admin/@Templates/Product/edit.latte", "")

        val markers = templateMarkers("app/Module/Admin/Product/ProductPresenter.php", presenter("actionEdit"))

        assertEquals(mapOf("actionEdit" to "app/Module/Admin/@Templates/Product/edit.latte"), markers)
    }

    fun testFlatTemplateNamedAfterPresenter() {
        myFixture.addFileToProject("app/Module/Admin/@Templates/Product.edit.latte", "")

        val markers = templateMarkers("app/Module/Admin/Product/ProductPresenter.php", presenter("actionEdit"))

        assertEquals(mapOf("actionEdit" to "app/Module/Admin/@Templates/Product.edit.latte"), markers)
    }

    fun testClosestTemplateNamedAfterPresenterWins() {
        myFixture.addFileToProject("app/Module/Admin/@Templates/Product/edit.latte", "")
        myFixture.addFileToProject("app/Module/Front/@Templates/Product/edit.latte", "")

        val markers = templateMarkers("app/Module/Admin/Product/ProductPresenter.php", presenter("actionEdit"))

        assertEquals(mapOf("actionEdit" to "app/Module/Admin/@Templates/Product/edit.latte"), markers)
    }

    fun testEquallyCloseTemplatesNamedAfterPresenterAreAllOffered() {
        myFixture.addFileToProject("app/Module/Admin/@Pages/Product/edit.latte", "")
        myFixture.addFileToProject("app/Module/Admin/@Views/Product/edit.latte", "")

        val markers = templateMarkers("app/Module/Admin/Product/ProductPresenter.php", presenter("actionEdit"))

        assertEquals(
            mapOf("actionEdit" to "app/Module/Admin/@Pages/Product/edit.latte, app/Module/Admin/@Views/Product/edit.latte"),
            markers
        )
    }

    fun testTemplateNamedAfterPresenterWhenTemplatesDirectoryHasNone() {
        myFixture.addFileToProject("app/Presenters/templates/Home/default.latte", "")
        myFixture.addFileToProject("app/Other/Product/edit.latte", "")

        val markers = templateMarkers("app/Presenters/ProductPresenter.php", presenter("renderEdit"))

        assertEquals(mapOf("renderEdit" to "app/Other/Product/edit.latte"), markers)
    }

    fun testTemplateNamedWithDashOrUnderscore() {
        myFixture.addFileToProject("app/Module/Admin/@Templates/Product-edit.latte", "")
        myFixture.addFileToProject("app/Module/Admin/@Templates/product_detail.latte", "")

        val markers = templateMarkers("app/Module/Admin/Product/ProductPresenter.php", presenter("renderEdit", "renderDetail"))

        assertEquals(
            mapOf(
                "renderEdit" to "app/Module/Admin/@Templates/Product-edit.latte",
                "renderDetail" to "app/Module/Admin/@Templates/product_detail.latte",
            ),
            markers
        )
    }

    fun testCapitalizedTemplateInDirectoryNamedAfterPresenter() {
        myFixture.addFileToProject("app/Module/Admin/@Templates/Product/Edit.latte", "")

        val markers = templateMarkers("app/Module/Admin/Product/ProductPresenter.php", presenter("renderEdit"))

        assertEquals(mapOf("renderEdit" to "app/Module/Admin/@Templates/Product/Edit.latte"), markers)
    }

    fun testTemplateNamedAfterPresenterIsDefaultView() {
        myFixture.addFileToProject("app/Module/Admin/@Templates/Product.latte", "")

        val markers = templateMarkers("app/Module/Admin/Product/ProductPresenter.php", presenter("renderDefault", "renderEdit"))

        assertEquals(mapOf("renderDefault" to "app/Module/Admin/@Templates/Product.latte"), markers)
    }

    fun testTemplateOfNearerPresenterOfSameNameIsLeftToIt() {
        myFixture.addFileToProject("app/Module/Front/@Templates/Product/edit.latte", "")
        myFixture.addFileToProject("app/Module/Front/Product/ProductPresenter.php", """
            <?php
            namespace App\Module\Front\Product;
            use Nette\Application\UI\Presenter;
            class ProductPresenter extends Presenter {
                public function renderEdit(): void {}
            }
        """.trimIndent())

        val markers = templateMarkers("app/Module/Admin/Product/ProductPresenter.php", presenter("renderEdit"))

        assertEmpty(markers.keys)
    }

    fun testMarkerOnRenderWhenViewHasBoth() {
        myFixture.addFileToProject("app/UI/Product/edit.latte", "")

        val markers = templateMarkers("app/UI/Product/ProductPresenter.php", presenter("actionEdit", "renderEdit"))

        assertEquals(setOf("renderEdit"), markers.keys)
    }

    fun testMarkerOnActionWithoutRender() {
        myFixture.addFileToProject("app/UI/Product/edit.latte", "")

        val markers = templateMarkers("app/UI/Product/ProductPresenter.php", presenter("actionEdit"))

        assertEquals(setOf("actionEdit"), markers.keys)
    }

    fun testCamelCaseViewName() {
        myFixture.addFileToProject("app/UI/Product/bulkEdit.latte", "")

        val markers = templateMarkers("app/UI/Product/ProductPresenter.php", presenter("renderBulkEdit"))

        assertEquals(setOf("renderBulkEdit"), markers.keys)
    }

    fun testNoMarkerWithoutTemplate() {
        myFixture.addFileToProject("app/UI/Product/default.latte", "")

        val markers = templateMarkers("app/UI/Product/ProductPresenter.php", presenter("renderEdit", "handleDelete", "startup"))

        assertEmpty(markers.keys)
    }

    fun testNoMarkerInAbstractPresenter() {
        myFixture.addFileToProject("app/UI/Base/default.latte", "")

        val markers = templateMarkers("app/UI/Base/BasePresenter.php", """
            <?php
            use Nette\Application\UI\Presenter;
            abstract class BasePresenter extends Presenter {
                public function renderDefault(): void {}
            }
        """.trimIndent())

        assertEmpty(markers.keys)
    }

    fun testTemplateSetInRenderOfPresenter() {
        myFixture.addFileToProject("app/UI/Product/form.latte", "")

        val markers = templateMarkers("app/UI/Product/ProductPresenter.php", presenterWithBodies(
            "renderEdit" to "\$this->template->setFile(__DIR__ . '/form.latte');"
        ))

        assertEquals(mapOf("renderEdit" to "app/UI/Product/form.latte"), markers)
    }

    /** The code may set the file only sometimes, so the template found by convention is offered too. */
    fun testTemplateSetInRenderOfPresenterIsOfferedWithConvention() {
        myFixture.addFileToProject("app/UI/Product/edit.latte", "")
        myFixture.addFileToProject("app/UI/Product/ajax.latte", "")

        val markers = templateMarkers("app/UI/Product/ProductPresenter.php", presenterWithBodies(
            "renderEdit" to "if (\$this->isAjax()) { \$this->template->setFile(__DIR__ . '/ajax.latte'); }"
        ))

        assertEquals(mapOf("renderEdit" to "app/UI/Product/ajax.latte, app/UI/Product/edit.latte"), markers)
    }

    fun testTemplateSetInActionOfPresenterIsOnRender() {
        myFixture.addFileToProject("app/UI/Product/form.latte", "")

        val markers = templateMarkers("app/UI/Product/ProductPresenter.php", presenterWithBodies(
            "actionEdit" to "\$template = \$this->getTemplate(); \$template->setFile(__DIR__ . '/form.latte');",
            "renderEdit" to "",
        ))

        assertEquals(mapOf("renderEdit" to "app/UI/Product/form.latte"), markers)
    }

    fun testOtherTemplatesOfPresenterAreNotItsTemplate() {
        myFixture.addFileToProject("app/UI/Product/edit.latte", "")
        myFixture.addFileToProject("app/UI/Product/chart.latte", "")
        myFixture.addFileToProject("app/UI/Product/email.latte", "")
        myFixture.addFileToProject("app/UI/Product/paginator.latte", "")

        val markers = templateMarkers("app/UI/Product/ProductPresenter.php", presenterWithBodies(
            "actionEdit" to "\$mail = \$this->createTemplate(); \$mail->setFile(__DIR__ . '/email.latte');",
            "renderEdit" to listOf(
                "\$this->template->chart = \$this->createTemplate()->renderToString(__DIR__ . '/chart.latte');",
                "\$this['paginator']->template->setFile(__DIR__ . '/paginator.latte');",
                "\$this->template->render(__DIR__ . '/chart.latte');",
            ).joinToString(" "),
        ))

        assertEquals(mapOf("renderEdit" to "app/UI/Product/edit.latte"), markers)
    }

    fun testTemplateSetInAbstractPresenter() {
        myFixture.addFileToProject("app/UI/Base/layout.latte", "")

        val markers = templateMarkers("app/UI/Base/BasePresenter.php", """
            <?php
            use Nette\Application\UI\Presenter;
            abstract class BasePresenter extends Presenter {
                public function renderDefault(): void { ${'$'}this->template->setFile(__DIR__ . '/layout.latte'); }
            }
        """.trimIndent())

        assertEquals(mapOf("renderDefault" to "app/UI/Base/layout.latte"), markers)
    }

    private fun presenterWithBodies(vararg methods: Pair<String, String>): String {
        return """
            <?php
            namespace App\UI\Product;
            use Nette\Application\UI\Presenter;
            class ProductPresenter extends Presenter {
                ${methods.joinToString("\n                ") { (name, body) -> "public function $name(): void { $body }" }}
            }
        """.trimIndent()
    }

    /** A control in app/UI/Menu with a render method of the body, and other members of the class. */
    private fun control(body: String, members: String = "", method: String = "render"): String {
        return listOf(
            "<?php",
            "namespace App\\UI\\Menu;",
            "use Nette\\Application\\UI\\Control;",
            "class MenuControl extends Control {",
            members,
            "public function $method(): void {",
            body,
            "}",
            "}",
        ).joinToString("\n")
    }

    fun testControlRendersTemplate() {
        myFixture.addFileToProject("app/UI/Menu/Menu.latte", "")

        val markers = templateMarkers("app/UI/Menu/MenuControl.php", control("\$this->template->render(__DIR__ . '/Menu.latte');"))

        assertEquals(mapOf("render" to "app/UI/Menu/Menu.latte"), markers)
    }

    fun testControlRendersTemplateFromGetter() {
        myFixture.addFileToProject("app/UI/Menu/Menu.latte", "")

        val markers = templateMarkers("app/UI/Menu/MenuControl.php", control("\$this->getTemplate()->render(__DIR__ . '/Menu.latte');"))

        assertEquals(mapOf("render" to "app/UI/Menu/Menu.latte"), markers)
    }

    fun testControlSetsTemplateFile() {
        myFixture.addFileToProject("app/UI/Menu/Menu.latte", "")

        val markers = templateMarkers("app/UI/Menu/MenuControl.php", control("""
            ${'$'}this->template->setFile(__DIR__ . '/Menu.latte');
            ${'$'}this->template->render();
        """.trimIndent()))

        assertEquals(mapOf("render" to "app/UI/Menu/Menu.latte"), markers)
    }

    fun testControlRendersTemplateToString() {
        myFixture.addFileToProject("app/UI/Menu/Menu.latte", "")

        val markers = templateMarkers("app/UI/Menu/MenuControl.php", control("echo \$this->template->renderToString(__DIR__ . '/Menu.latte');"))

        assertEquals(mapOf("render" to "app/UI/Menu/Menu.latte"), markers)
    }

    fun testControlRendersTemplateInVariable() {
        myFixture.addFileToProject("app/UI/Menu/Menu.latte", "")

        val markers = templateMarkers("app/UI/Menu/MenuControl.php", control("""
            ${'$'}template = ${'$'}this->getTemplate();
            ${'$'}template->items = [];
            ${'$'}template->render(__DIR__ . '/Menu.latte');
        """.trimIndent()))

        assertEquals(mapOf("render" to "app/UI/Menu/Menu.latte"), markers)
    }

    fun testControlRendersCreatedTemplate() {
        myFixture.addFileToProject("app/UI/Menu/Menu.latte", "")

        val markers = templateMarkers("app/UI/Menu/MenuControl.php", control("""
            ${'$'}template = ${'$'}this->createTemplate();
            ${'$'}template->render(__DIR__ . '/Menu.latte');
        """.trimIndent()))

        assertEquals(mapOf("render" to "app/UI/Menu/Menu.latte"), markers)
    }

    fun testControlRendersTemplateInNamedRenderMethods() {
        myFixture.addFileToProject("app/UI/Menu/Menu.latte", "")
        myFixture.addFileToProject("app/UI/Menu/MenuSmall.latte", "")

        val markers = templateMarkers("app/UI/Menu/MenuControl.php", control(
            "\$this->template->render(__DIR__ . '/Menu.latte');",
            members = "public function renderSmall(): void { \$this->template->render(__DIR__ . '/MenuSmall.latte'); }",
        ))

        assertEquals(mapOf("render" to "app/UI/Menu/Menu.latte", "renderSmall" to "app/UI/Menu/MenuSmall.latte"), markers)
    }

    fun testControlRendersTemplateOfClassConstant() {
        myFixture.addFileToProject("app/UI/Menu/templates/Menu.latte", "")

        val markers = templateMarkers("app/UI/Menu/MenuControl.php", control(
            "\$this->template->render(self::TEMPLATE);",
            members = "private const TEMPLATE = __DIR__ . '/templates/Menu.latte';",
        ))

        assertEquals(mapOf("render" to "app/UI/Menu/templates/Menu.latte"), markers)
    }

    fun testControlRendersTemplateUpTheTree() {
        myFixture.addFileToProject("app/templates/components/Menu.latte", "")

        val markers = templateMarkers("app/UI/Menu/MenuControl.php", control("\$this->template->render(__DIR__ . '/../../templates/components/Menu.latte');"))

        assertEquals(mapOf("render" to "app/templates/components/Menu.latte"), markers)
    }

    /** As reported in #6: a constant defined in the Bootstrap of nette/web-project from a property set in its constructor. */
    fun testControlRendersTemplateInConstantDirectory() {
        myFixture.addFileToProject("app/Bootstrap.php", """
            <?php
            namespace App;
            use Nette\Bootstrap\Configurator;
            class Bootstrap {
                private Configurator ${'$'}configurator;
                private string ${'$'}rootDir;
                public function __construct() {
                    ${'$'}this->rootDir = dirname(__DIR__);
                    ${'$'}this->configurator = new Configurator;
                }
                public function bootWebApplication(): void {
                    define('TEMPLATES_DIR', ${'$'}this->rootDir . '/src/views');
                }
            }
        """.trimIndent())
        myFixture.addFileToProject("src/views/components/HeroBanner.latte", "")

        val markers = templateMarkers("app/UI/HeroBanner/HeroBanner.php", """
            <?php
            namespace App\UI\HeroBanner;
            use Nette\Application\UI\Control;
            class HeroBanner extends Control {
                public function render(): void {
                    ${'$'}this->template->render(\TEMPLATES_DIR . '/components/HeroBanner.latte');
                }
            }
        """.trimIndent())

        assertEquals(mapOf("render" to "src/views/components/HeroBanner.latte"), markers)
    }

    /** A tests bootstrap that defines the constant for its fixtures doesn't hide the template of the app. */
    fun testControlRendersTemplateInConstantDirectoryDefinedTwice() {
        myFixture.addFileToProject("tests/bootstrap.php", "<?php\ndefine('TEMPLATES_DIR', __DIR__ . '/fixtures/views');")
        myFixture.addFileToProject("app/bootstrap.php", "<?php\ndefine('TEMPLATES_DIR', dirname(__DIR__) . '/src/views');")
        myFixture.addFileToProject("src/views/components/HeroBanner.latte", "")

        val markers = templateMarkers("app/UI/Menu/MenuControl.php", control("\$this->template->render(\\TEMPLATES_DIR . '/components/HeroBanner.latte');"))

        assertEquals(mapOf("render" to "src/views/components/HeroBanner.latte"), markers)
    }

    /** A stub for static analysis gives the constant an empty value, the path still ends as the template's does. */
    fun testControlRendersTemplateInConstantDirectoryStubbedEmpty() {
        myFixture.addFileToProject("stubs/constants.php", "<?php\nconst TEMPLATES_DIR = '';")
        myFixture.addFileToProject("src/views/components/HeroBanner.latte", "")

        val markers = templateMarkers("app/UI/Menu/MenuControl.php", control("\$this->template->render(\\TEMPLATES_DIR . '/components/HeroBanner.latte');"))

        assertEquals(mapOf("render" to "src/views/components/HeroBanner.latte"), markers)
    }

    fun testControlRendersTemplateOfPropertySetInConstructor() {
        myFixture.addFileToProject("app/UI/Menu/templates/Menu.latte", "")

        val markers = templateMarkers("app/UI/Menu/MenuControl.php", control(
            "\$this->template->render(\$this->file);",
            members = "private ?string \$file = null; public function __construct() { \$this->file = __DIR__ . '/templates/Menu.latte'; }",
        ))

        assertEquals(mapOf("render" to "app/UI/Menu/templates/Menu.latte"), markers)
    }

    fun testControlRendersOneOfTemplates() {
        myFixture.addFileToProject("app/UI/Menu/Menu.latte", "")
        myFixture.addFileToProject("app/UI/Menu/MenuEmpty.latte", "")

        val markers = templateMarkers("app/UI/Menu/MenuControl.php", control("""
            ${'$'}file = __DIR__ . '/Menu.latte';
            if (!${'$'}this->items) { ${'$'}file = __DIR__ . '/MenuEmpty.latte'; }
            ${'$'}this->template->render(${'$'}file);
        """.trimIndent()))

        assertEquals(mapOf("render" to "app/UI/Menu/Menu.latte, app/UI/Menu/MenuEmpty.latte"), markers)
    }

    fun testControlRendersTemplateOfUnknownDirectoryByEnding() {
        myFixture.addFileToProject("resources/views/components/Menu.latte", "")
        myFixture.addFileToProject("resources/views/Menu.latte", "")

        val markers = templateMarkers("app/UI/Menu/MenuControl.php", control(
            "\$this->template->render(\$this->viewsDir . '/components/Menu.latte');",
            members = "public function __construct(private string \$viewsDir) {}",
        ))

        assertEquals(mapOf("render" to "resources/views/components/Menu.latte"), markers)
    }

    fun testNearestTemplateOfUnknownDirectoryWins() {
        myFixture.addFileToProject("app/Admin/components/Menu.latte", "")
        myFixture.addFileToProject("app/Front/components/Menu.latte", "")

        val markers = templateMarkers("app/Admin/Menu/MenuControl.php", control("\$this->template->render(\$this->dir . '/components/Menu.latte');"))

        assertEquals(mapOf("render" to "app/Admin/components/Menu.latte"), markers)
    }

    fun testUnknownDirectoryMayEndInPartOfDirectoryName() {
        myFixture.addFileToProject("app/UI/Menu/Menu/default.latte", "")
        myFixture.addFileToProject("app/UI/Menu/AdminMenu/default.latte", "")

        val markers = templateMarkers("app/UI/Menu/MenuControl.php", control("\$this->template->render(\$this->dir . 'Menu/default.latte');"))

        assertEmpty(markers.keys)
    }

    fun testNoMarkerForFileNameAloneInUnknownDirectory() {
        myFixture.addFileToProject("app/UI/Menu/Menu.latte", "")

        val markers = templateMarkers("app/UI/Menu/MenuControl.php", control("\$this->template->render(\$this->dir . '/Menu.latte');"))

        assertEmpty(markers.keys)
    }

    fun testNoMarkerForFileNameFromVariable() {
        myFixture.addFileToProject("app/UI/Menu/Menu.latte", "")

        val markers = templateMarkers("app/UI/Menu/MenuControl.php", control("\$this->template->render(__DIR__ . '/' . \$this->getName() . '.latte');"))

        assertEmpty(markers.keys)
    }

    fun testNoMarkerForMissingTemplate() {
        val markers = templateMarkers("app/UI/Menu/MenuControl.php", control("\$this->template->render(__DIR__ . '/Menu.latte');"))

        assertEmpty(markers.keys)
    }

    fun testNoMarkerForRenderOfOtherObject() {
        myFixture.addFileToProject("app/UI/Menu/Menu.latte", "")

        val markers = templateMarkers("app/UI/Menu/MenuControl.php", control("\$this->grid->render(__DIR__ . '/Menu.latte');"))

        assertEmpty(markers.keys)
    }

    fun testNoMarkerOnOtherMethodsOfControl() {
        myFixture.addFileToProject("app/UI/Menu/Menu.latte", "")

        val markers = templateMarkers("app/UI/Menu/MenuControl.php", control(
            "\$this->template->setFile(__DIR__ . '/Menu.latte');",
            method = "handleRefresh",
        ))

        assertEmpty(markers.keys)
    }

    fun testNoMarkerInControlByNameOfTemplate() {
        myFixture.addFileToProject("app/UI/Menu/default.latte", "")

        val markers = templateMarkers("app/UI/Menu/MenuControl.php", """
            <?php
            use Nette\Application\UI\Control;
            class MenuControl extends Control {
                public function renderDefault(): void {}
            }
        """.trimIndent())

        assertEmpty(markers.keys)
    }

    fun testNoMarkerOutsideControl() {
        myFixture.addFileToProject("app/Mail/Mail.latte", "")

        val markers = templateMarkers("app/Mail/MailRenderer.php", """
            <?php
            class MailRenderer {
                public function render(): void { ${'$'}this->template->render(__DIR__ . '/Mail.latte'); }
            }
        """.trimIndent())

        assertEmpty(markers.keys)
    }
}
