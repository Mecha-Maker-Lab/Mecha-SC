package com.mmlab.mechasm.konsist

import com.google.common.truth.Truth.assertWithMessage
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Test

/**
 * اختبار النصوص: كل مفتاح موجود بالعربية والإنجليزية، نفس العناصر النائبة (%1$s…)،
 * أرقام لاتينية فقط، وصيغ الجمع العربية الست كاملة.
 */
class StringsTest {
    private val root = generateSequence(File("").absoluteFile) { it.parentFile }.first { File(it, "settings.gradle.kts").exists() }
    private val placeholder = Regex("%\\d+\\$[sd]")

    private data class Res(val strings: Map<String, String>, val plurals: Map<String, Map<String, String>>)

    private fun parse(f: File): Res {
        if (!f.exists()) return Res(emptyMap(), emptyMap())
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(f)
        val strings = doc.getElementsByTagName("string").let { nl ->
            // النصوص غير القابلة للترجمة (اسم التطبيق) لا تُكرَّر في العربية
            (0 until nl.length).map { nl.item(it) }
                .filter { it.attributes.getNamedItem("translatable")?.nodeValue != "false" }
                .associate { it.attributes.getNamedItem("name").nodeValue to it.textContent }
        }
        val plurals = doc.getElementsByTagName("plurals").let { nl ->
            (0 until nl.length).associate { i ->
                val p = nl.item(i)
                val items = p.childNodes.let { c -> (0 until c.length).map { c.item(it) }.filter { it.nodeName == "item" } }
                p.attributes.getNamedItem("name").nodeValue to items.associate { it.attributes.getNamedItem("quantity").nodeValue to it.textContent }
            }
        }
        return Res(strings, plurals)
    }

    private val modules = root.walkTopDown().filter { it.path.endsWith("src/main/res/values/strings.xml") && "/build/" !in it.path }.toList()

    @Test fun `every module has matching arabic and english keys and placeholders`() {
        assertWithMessage("modules").that(modules).isNotEmpty()
        modules.forEach { en ->
            val ar = File(en.parentFile.parentFile, "values-ar/strings.xml")
            val e = parse(en)
            val a = parse(ar)
            assertWithMessage("${en.path} keys").that(a.strings.keys).containsExactlyElementsIn(e.strings.keys)
            assertWithMessage("${en.path} plurals").that(a.plurals.keys).containsExactlyElementsIn(e.plurals.keys)
            e.strings.forEach { (k, v) ->
                assertWithMessage("$k placeholders").that(placeholder.findAll(a.strings[k].orEmpty()).map { it.value }.toSet())
                    .isEqualTo(placeholder.findAll(v).map { it.value }.toSet())
            }
        }
    }

    @Test fun `arabic uses latin digits and complete plural forms`() {
        val easternDigits = Regex("[\\u0660-\\u0669\\u06F0-\\u06F9]")
        modules.map { File(it.parentFile.parentFile, "values-ar/strings.xml") }.filter { it.exists() }.forEach { f ->
            val r = parse(f)
            (r.strings.values + r.plurals.values.flatMap { it.values }).forEach {
                assertWithMessage("${f.path}: $it").that(easternDigits.containsMatchIn(it)).isFalse()
            }
            r.plurals.forEach { (k, items) ->
                assertWithMessage("$k").that(items.keys).containsExactly("zero", "one", "two", "few", "many", "other")
            }
        }
    }

    // مفتاح مكرر بين وحدتين يجعل دمج الموارد يختار أحدهما بصمت فيظهر نص قديم (ERRORS #12)
    @Test fun `no key is defined in two modules`() {
        val keys = modules.flatMap { f -> parse(f).strings.keys }
        assertWithMessage("duplicate keys").that(keys.groupingBy { it }.eachCount().filterValues { it > 1 }.keys).isEmpty()
    }

    @Test fun `every language has the same keys as english`() {
        modules.forEach { en ->
            en.parentFile.parentFile.listFiles().orEmpty().filter { it.name.startsWith("values-") && File(it, "strings.xml").exists() }.forEach { dir ->
                assertWithMessage("${dir.path} keys").that(parse(File(dir, "strings.xml")).strings.keys).containsExactlyElementsIn(parse(en).strings.keys)
            }
        }
    }

    @Test fun `no string is empty`() {
        modules.flatMap { listOf(it, File(it.parentFile.parentFile, "values-ar/strings.xml")) }.filter { it.exists() }.forEach { f ->
            parse(f).strings.forEach { (k, v) -> assertWithMessage("${f.path} $k").that(v.isNotBlank()).isTrue() }
        }
    }
}
