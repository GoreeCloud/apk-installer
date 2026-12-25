package com.goreecloud.apkinstaller

import org.junit.Assert.*
import org.junit.Test

class SplitSelectionTest {
    private val pkg = "com.example.app"
    private val phone = DeviceProfile(listOf("arm64-v8a", "armeabi-v7a"), 420, listOf("en", "iw"))
    private fun base(required: List<String> = emptyList(), needs: Boolean = false, id: String = pkg, code: Long = 7) =
        SplitDescriptor(id, code, null, SplitRole.BASE, requiredSplitTypes = required, splitsRequired = needs)
    private fun config(name: String, target: String? = null, types: List<String> = emptyList(), code: Long = 7) =
        SplitDescriptor(pkg, code, name, SplitRole.CONFIGURATION, configForSplit = target, splitTypes = types)
    private fun feature(name: String, vararg uses: String) = SplitDescriptor(pkg, 7, name, SplitRole.FEATURE, uses.toList())
    private fun plan(vararg d: SplitDescriptor, device: DeviceProfile = phone) =
        planParts(d.mapIndexed { i, x -> "f$i.apk" to x }, device)
    private fun names(p: PartPlan) = p.selected.map { it.descriptor.splitName ?: "base" }.toSet()
    private fun problem(vararg d: SplitDescriptor, device: DeviceProfile = phone): String =
        assertThrows(SetProblem::class.java) { plan(*d, device = device) }.message!!

    @Test fun picksOneProcessorTheClosestSharperScreenAndTheDeviceLanguages() {
        val p = plan(base(), config("config.arm64_v8a"), config("config.armeabi_v7a"), config("config.x86"),
            config("config.hdpi"), config("config.xxhdpi"), config("config.xxxhdpi"),
            config("config.en"), config("config.he"), config("config.fr"), config("config.pt_br"))
        assertEquals(setOf("base", "config.arm64_v8a", "config.xxhdpi", "config.en", "config.he"), names(p))
        assertTrue(p.missing.isEmpty())
    }

    @Test fun fallsBackToTheSharpestScreenAndTheSecondProcessor() {
        val p = plan(base(), config("config.armeabi_v7a"), config("config.mdpi"), config("config.hdpi"))
        assertEquals(setOf("base", "config.armeabi_v7a", "config.hdpi"), names(p))
    }

    @Test fun choosesTheScreenSeparatelyForEachFeature() {
        val p = plan(base(), feature("camera"), config("config.xhdpi"), config("camera.config.xxhdpi", "camera"), config("camera.config.mdpi", "camera"))
        assertEquals(setOf("base", "camera", "config.xhdpi", "camera.config.xxhdpi"), names(p))
    }

    @Test fun refusesSetsThatCannotWorkAndSaysWhy() {
        assertTrue(problem(config("config.en")).startsWith("The main part"))
        assertTrue(problem(base(), config("config.x86")).contains("different processor"))
        assertTrue(problem(base(), base()).contains("several kinds of device"))
        assertTrue(problem(base(), base(id = "com.example.other")).contains("several different apps"))
        assertTrue(problem(base(), config("config.en", code = 8)).contains("different apps or versions"))
        assertTrue(problem(base(), feature("a", "missing")).contains("don't fit together"))
        assertTrue(problem(base(), feature("a", "b"), feature("b", "a")).contains("don't fit together"))
        assertTrue(assertThrows(SetProblem::class.java) { planParts(emptyList(), phone) }.message!!.contains("no apps"))
    }

    @Test fun reportsPartsTheAppSaysItNeeds() {
        val needs = listOf("base__abi", "base__density")
        assertEquals(listOf("the part for your screen"),
            plan(base(needs), config("config.arm64_v8a", types = listOf("base__abi"))).missing)
        assertTrue(plan(base(needs), config("config.arm64_v8a", types = listOf("base__abi")),
            config("config.xxhdpi", types = listOf("base__density"))).missing.isEmpty())
        assertEquals(listOf("the other parts of this app"), plan(base(needs = true)).missing)
    }

    @Test fun turningPartsOnAndOffKeepsFeaturesTogether() {
        val start = plan(base(), feature("maps"), feature("trips", "maps"), config("maps.config.en", "maps"), config("config.fr"))
        val without = togglePart(start, "f1.apk")
        assertEquals("a feature takes its dependents and its parts with it", setOf("base"), names(without))
        assertEquals("a feature brings back what it needs", setOf("base", "maps", "trips"), names(togglePart(without, "f2.apk")))
        assertTrue("config.fr" in names(togglePart(start, "f4.apk")))
        assertEquals("a part of an inactive feature stays off", setOf("base"), names(togglePart(without, "f3.apk")))
        assertEquals("required parts can't be removed", start, togglePart(start, "f0.apk"))
        assertEquals(start, togglePart(start, "unknown"))
    }

    @Test fun unknownPartsAreKeptAndNeverGuessed() {
        assertEquals(PartKind.OTHER to "assets_1", classifyPart(config("assets_1")))
        assertEquals(PartKind.OTHER to "config.somethingelse", classifyPart(config("config.somethingelse")))
        assertEquals(PartKind.LANGUAGE to "pt_br", classifyPart(config("config.pt_BR")))
        assertEquals(PartKind.PROCESSOR to "x86_64", classifyPart(config("maps.config.x86_64", "maps")))
    }
}
