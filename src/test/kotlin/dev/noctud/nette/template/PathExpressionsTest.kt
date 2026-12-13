package dev.noctud.nette.template

import com.intellij.psi.util.PsiTreeUtil
import com.jetbrains.php.lang.psi.elements.AssignmentExpression
import com.jetbrains.php.lang.psi.elements.Variable
import dev.noctud.nette.BaseNetteTestCase

class PathExpressionsTest : BaseNetteTestCase() {

    /** The paths the value assigned to `$path` builds, in a method of a class in app/UI/Menu. */
    private fun evaluate(expression: String, classBody: String = "", beforeAssignment: String = ""): List<KnownPath> {
        val file = myFixture.addFileToProject("app/UI/Menu/MenuControl.php", listOf(
            "<?php",
            "namespace App\\UI\\Menu;",
            "class MenuControl {",
            classBody,
            "public function render(string \$view = 'default'): void {",
            beforeAssignment,
            "\$path = $expression;",
            "}",
            "}",
        ).joinToString("\n"))

        val assignment = PsiTreeUtil.findChildrenOfType(file, AssignmentExpression::class.java)
            .single { (it.variable as? Variable)?.name == "path" }

        return PathExpressions.evaluate(assignment.value)
    }

    private fun complete(path: String) = KnownPath(path, true)

    private fun endingWith(path: String) = KnownPath(path, false)

    private val unknown = listOf(KnownPath.UNKNOWN)

    fun testStringLiteral() {
        assertEquals(listOf(complete("/var/www/templates/menu.latte")), evaluate("'/var/www/templates/menu.latte'"))
    }

    fun testDirectoryOfFile() {
        assertEquals(listOf(complete("/src/app/UI/Menu/templates/menu.latte")), evaluate("__DIR__ . '/templates/menu.latte'"))
    }

    fun testMagicConstantInLowerCase() {
        assertEquals(listOf(complete("/src/app/UI/Menu/menu.latte")), evaluate("__dir__ . '/menu.latte'"))
    }

    fun testFile() {
        assertEquals(listOf(complete("/src/app/UI/Menu/MenuControl.php")), evaluate("__FILE__"))
    }

    fun testParentheses() {
        assertEquals(listOf(complete("/src/app/UI/Menu/templates/menu.latte")), evaluate("(__DIR__ . '/templates') . '/menu.latte'"))
    }

    fun testDirectorySeparator() {
        assertEquals(listOf(complete("/src/app/UI/Menu/menu.latte")), evaluate("__DIR__ . DIRECTORY_SEPARATOR . 'menu.latte'"))
    }

    fun testDirname() {
        assertEquals(listOf(complete("/src/app/UI/templates/menu.latte")), evaluate("dirname(__DIR__) . '/templates/menu.latte'"))
    }

    fun testDirnameWithLevels() {
        assertEquals(listOf(complete("/src/app/templates/menu.latte")), evaluate("dirname(__DIR__, 2) . '/templates/menu.latte'"))
    }

    fun testDirnameOfFile() {
        assertEquals(listOf(complete("/src/app/UI/Menu/menu.latte")), evaluate("dirname(__FILE__) . '/menu.latte'"))
    }

    fun testDirnameUpToRoot() {
        assertEquals(listOf(complete("/")), evaluate("dirname('/var')"))
    }

    fun testDirnameOfFileName() {
        assertEquals(listOf(complete(".")), evaluate("dirname('menu.latte')"))
    }

    fun testDirnameWithBackslashes() {
        assertEquals(listOf(complete("C:\\www")), evaluate("dirname('C:\\www\\app')"))
    }

    fun testDirnameWithHugeLevelsStopsAtRoot() {
        assertEquals(listOf(complete("/")), evaluate("dirname(__DIR__, 2147483647)"))
    }

    fun testUnknownStartKeepsEnd() {
        assertEquals(listOf(endingWith("/templates/menu.latte")), evaluate("\$this->getDir() . '/templates/menu.latte'"))
    }

    fun testUnknownMiddleKeepsWhatFollows() {
        assertEquals(listOf(endingWith("/menu.latte")), evaluate("__DIR__ . '/' . \$this->getDir() . '/menu.latte'"))
    }

    fun testUnknownEnd() {
        assertEquals(unknown, evaluate("__DIR__ . '/' . \$this->getName()"))
    }

    fun testDirnameOfUnknownStart() {
        assertEquals(listOf(endingWith("/src/menu.latte")), evaluate("dirname(\$this->getDir() . '/src/views') . '/menu.latte'"))
    }

    fun testDirnameWithUnknownLevels() {
        assertEquals(unknown, evaluate("dirname(__DIR__, \$this->getLevels())"))
    }

    fun testClassConstant() {
        assertEquals(
            listOf(complete("/src/app/UI/Menu/menu.latte")),
            evaluate("self::TEMPLATE", classBody = "private const TEMPLATE = __DIR__ . '/menu.latte';")
        )
    }

    fun testStaticClassConstant() {
        assertEquals(
            listOf(complete("/src/app/UI/Menu/menu.latte")),
            evaluate("static::TEMPLATE", classBody = "protected const TEMPLATE = __DIR__ . '/menu.latte';")
        )
    }

    fun testConstantOfOtherClassInOtherFile() {
        myFixture.addFileToProject("app/Templates.php", """
            <?php
            namespace App;
            final class Templates {
                public const DIR = __DIR__ . '/templates';
            }
        """.trimIndent())

        assertEquals(listOf(complete("/src/app/templates/menu.latte")), evaluate("\\App\\Templates::DIR . '/menu.latte'"))
    }

    fun testGlobalConstant() {
        myFixture.addFileToProject("app/constants.php", """
            <?php
            const TEMPLATES_DIR = __DIR__ . '/templates';
        """.trimIndent())

        assertEquals(listOf(complete("/src/app/templates/menu.latte")), evaluate("\\TEMPLATES_DIR . '/menu.latte'"))
    }

    fun testDefinedConstant() {
        myFixture.addFileToProject("app/bootstrap.php", """
            <?php
            define('TEMPLATES_DIR', dirname(__DIR__) . '/views');
        """.trimIndent())

        assertEquals(listOf(complete("/src/views/menu.latte")), evaluate("TEMPLATES_DIR . '/menu.latte'"))
    }

    fun testConstantDefinedFromUnknownValue() {
        myFixture.addFileToProject("app/bootstrap.php", """
            <?php
            define('TEMPLATES_DIR', getenv('ROOT') . '/views');
        """.trimIndent())

        assertEquals(listOf(endingWith("/views/menu.latte")), evaluate("TEMPLATES_DIR . '/menu.latte'"))
    }

    fun testConstantDefinedInMoreFiles() {
        myFixture.addFileToProject("app/bootstrap.php", "<?php\ndefine('TEMPLATES_DIR', dirname(__DIR__) . '/views');")
        myFixture.addFileToProject("tests/bootstrap.php", "<?php\ndefine('TEMPLATES_DIR', __DIR__ . '/fixtures');")

        assertEquals(
            setOf(complete("/src/views/menu.latte"), complete("/src/tests/fixtures/menu.latte")),
            evaluate("TEMPLATES_DIR . '/menu.latte'").toSet()
        )
    }

    fun testConstantDefinedInMethodFromProperty() {
        myFixture.addFileToProject("app/Bootstrap.php", """
            <?php
            namespace App;
            class Bootstrap {
                private string ${'$'}rootDir;
                public function __construct() {
                    ${'$'}this->rootDir = dirname(__DIR__);
                }
                public function bootWebApplication(): void {
                    define('TEMPLATES_DIR', ${'$'}this->rootDir . '/src/views');
                }
            }
        """.trimIndent())

        assertEquals(listOf(complete("/src/src/views/menu.latte")), evaluate("\\TEMPLATES_DIR . '/menu.latte'"))
    }

    fun testPropertiesReferringToEachOther() {
        assertEquals(
            unknown,
            evaluate("\$this->a", classBody = """
                private string ${'$'}a;
                private string ${'$'}b;
                public function __construct() { ${'$'}this->a = ${'$'}this->b; ${'$'}this->b = ${'$'}this->a; }
            """.trimIndent())
        )
    }

    fun testVariableJoinedWithItself() {
        assertEquals(unknown, evaluate("\$file", beforeAssignment = "\$file = \$file . \$file . \$file . \$file;"))
    }

    /** Each variable is two of the one before, a path over a million times long if worked out each time it's used. */
    fun testVariablesDoublingEachOther() {
        val doubling = (1..40).joinToString(" ") { "\$a$it = \$a${it - 1} . \$a${it - 1};" }

        assertEquals(unknown, evaluate("\$a40", beforeAssignment = "\$a0 = __DIR__; $doubling"))
    }

    fun testPropertyDefault() {
        assertEquals(
            listOf(complete("/src/app/UI/Menu/menu.latte")),
            evaluate("\$this->template", classBody = "private string \$template = __DIR__ . '/menu.latte';")
        )
    }

    fun testPropertyAssignedInConstructor() {
        assertEquals(
            listOf(complete("/src/app/UI/Menu/templates/menu.latte")),
            evaluate("\$this->dir . '/menu.latte'", classBody = """
                private string ${'$'}dir;
                public function __construct() { ${'$'}this->dir = __DIR__ . '/templates'; }
            """.trimIndent())
        )
    }

    fun testPropertyWithNullDefaultAssignedInConstructor() {
        assertEquals(
            listOf(complete("/src/app/UI/Menu/templates/menu.latte")),
            evaluate("\$this->file", classBody = """
                private ?string ${'$'}file = null;
                public function __construct() { ${'$'}this->file = __DIR__ . '/templates/menu.latte'; }
            """.trimIndent())
        )
    }

    fun testPropertyAssignedTwice() {
        assertEquals(
            listOf(complete("/src/app/UI/Menu/a/menu.latte"), complete("/src/app/UI/Menu/b/menu.latte")),
            evaluate("\$this->dir . '/menu.latte'", classBody = """
                private string ${'$'}dir;
                public function __construct() { ${'$'}this->dir = __DIR__ . '/a'; }
                public function setDir(): void { ${'$'}this->dir = __DIR__ . '/b'; }
            """.trimIndent())
        )
    }

    fun testPromotedProperty() {
        assertEquals(
            listOf(endingWith("/menu.latte")),
            evaluate("\$this->dir . '/menu.latte'", classBody = "public function __construct(private string \$dir) {}")
        )
    }

    fun testVariable() {
        assertEquals(
            listOf(complete("/src/app/UI/Menu/menu.latte")),
            evaluate("\$file", beforeAssignment = "\$file = __DIR__ . '/menu.latte';")
        )
    }

    fun testVariableAssignedTwice() {
        assertEquals(
            listOf(complete("/src/app/UI/Menu/a.latte"), complete("/src/app/UI/Menu/b.latte")),
            evaluate("\$file", beforeAssignment = "\$file = __DIR__ . '/a.latte'; if (true) { \$file = __DIR__ . '/b.latte'; }")
        )
    }

    fun testVariableJoinedTo() {
        assertEquals(
            setOf(complete("/src/app/UI/Menu"), endingWith("/menu.latte")),
            evaluate("\$file", beforeAssignment = "\$file = __DIR__; \$file .= '/menu.latte';").toSet()
        )
    }

    fun testParameterDefault() {
        assertEquals(listOf(complete("/src/app/UI/Menu/default.latte")), evaluate("__DIR__ . '/' . \$view . '.latte'"))
    }

    fun testInterpolatedVariable() {
        assertEquals(
            listOf(complete("/src/app/UI/Menu/templates/menu.latte")),
            evaluate("\"\$dir/menu.latte\"", beforeAssignment = "\$dir = __DIR__ . '/templates';")
        )
    }

    fun testInterpolatedExpressionInBraces() {
        assertEquals(listOf(endingWith("/templates/menu.latte")), evaluate("\"{\$this->getDir()}/templates/menu.latte\""))
    }

    fun testInterpolatedPropertyWithoutBraces() {
        assertEquals(
            listOf(complete("/src/app/UI/Menu/templates/menu.latte")),
            evaluate("\"\$this->dir/menu.latte\"", classBody = "private string \$dir = __DIR__ . '/templates';")
        )
    }

    fun testInterpolatedUnknownVariable() {
        assertEquals(listOf(endingWith(".latte")), evaluate("\"templates/{\$name}.latte\""))
    }

    fun testDoubleQuotedWithoutVariables() {
        assertEquals(listOf(complete("templates/menu.latte")), evaluate("\"templates/menu.latte\""))
    }
}
