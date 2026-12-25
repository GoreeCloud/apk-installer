package com.goreecloud.apkinstaller

/** What one APK in a set is for, judged from its manifest identity and never from its file name. */
internal enum class PartKind { BASE, FEATURE, PROCESSOR, SCREEN, LANGUAGE, OTHER }

internal data class DeviceProfile(val abis: List<String>, val densityDpi: Int, val languages: List<String>)

internal data class PartChoice(
    val member: String,
    val descriptor: SplitDescriptor,
    val kind: PartKind,
    val value: String? = null,
    val selected: Boolean = true,
    /** Locked parts are either required on this device or cannot run on it. */
    val locked: Boolean = false
)

internal data class PartPlan(val parts: List<PartChoice>, val missing: List<String> = emptyList()) {
    val selected: List<PartChoice> get() = parts.filter { it.selected }
}

/** A set this app understands but cannot install, with a reason a person can act on. */
internal class SetProblem(message: String) : IllegalArgumentException(message)

private val abiNames = mapOf(
    "arm64_v8a" to "arm64-v8a", "armeabi_v7a" to "armeabi-v7a", "armeabi" to "armeabi",
    "x86_64" to "x86_64", "x86" to "x86", "mips" to "mips", "mips64" to "mips64"
)
private val densities = mapOf(
    "ldpi" to 120, "mdpi" to 160, "tvdpi" to 213, "hdpi" to 240,
    "xhdpi" to 320, "xxhdpi" to 480, "xxxhdpi" to 640
)
private val languagePattern = Regex("[a-z]{2,3}(?:[_-][a-z0-9]{2,8})*")
// Android still reports these three languages by their old codes on some versions.
private val oldLanguages = mapOf("iw" to "he", "ji" to "yi", "in" to "id")

private fun language(value: String): String =
    value.lowercase().split('_', '-').first().let { oldLanguages[it] ?: it }

internal fun classifyPart(descriptor: SplitDescriptor): Pair<PartKind, String?> = when (descriptor.role) {
    SplitRole.BASE -> PartKind.BASE to null
    SplitRole.FEATURE -> PartKind.FEATURE to descriptor.splitName
    SplitRole.CONFIGURATION -> {
        val name = descriptor.splitName.orEmpty().lowercase()
        val token = if ("config." in name) name.substringAfterLast("config.") else ""
        when {
            token in abiNames -> PartKind.PROCESSOR to abiNames.getValue(token)
            token in densities -> PartKind.SCREEN to token
            languagePattern.matches(token) -> PartKind.LANGUAGE to token
            else -> PartKind.OTHER to descriptor.splitName
        }
    }
}

/**
 * Pick the parts this device needs. The caller has staged every file privately and
 * read each manifest. Android repeats the identity and signature checks on commit.
 */
internal fun planParts(items: List<Pair<String, SplitDescriptor>>, device: DeviceProfile): PartPlan {
    if (items.isEmpty()) throw SetProblem("This file contains no apps.")
    val bases = items.filter { it.second.role == SplitRole.BASE }
    if (bases.isEmpty()) throw SetProblem("The main part of the app is missing from this file. Get the complete download and try again.")
    if (bases.map { it.second.packageName }.distinct().size > 1)
        throw SetProblem("This file holds several different apps. Extract it and open the apps one at a time.")
    if (bases.size > 1)
        throw SetProblem("This file holds versions of the app for several kinds of device. APK Installer can't choose between them yet.")
    if (items.any { it.second.packageName != bases.single().second.packageName ||
            it.second.versionCode != bases.single().second.versionCode })
        throw SetProblem("The parts in this file come from different apps or versions, so they can't be installed together.")

    val sorted = items.map { (member, descriptor) -> Triple(member, descriptor, classifyPart(descriptor)) }
    val offered = sorted.filter { it.third.first == PartKind.PROCESSOR }.mapNotNull { it.third.second }.toSet()
    val abi = device.abis.firstOrNull { it in offered }
    if (offered.isNotEmpty() && abi == null)
        throw SetProblem("This app was made for a different processor (" + offered.sorted().joinToString() + ") and won't run on this device.")
    val wanted = device.languages.map(::language).toSet()
    // One screen density for each module: the closest one that is at least as sharp.
    val screens = sorted.filter { it.third.first == PartKind.SCREEN }
        .groupBy { it.second.configForSplit.orEmpty() }
        .mapValues { (_, parts) ->
            val offeredDpi = parts.mapNotNull { densities[it.third.second] }.sorted()
            offeredDpi.firstOrNull { it >= device.densityDpi } ?: offeredDpi.last()
        }
    val parts = sorted.map { (member, descriptor, type) ->
        val (kind, value) = type
        when (kind) {
            PartKind.BASE -> PartChoice(member, descriptor, kind, value, selected = true, locked = true)
            PartKind.PROCESSOR -> PartChoice(member, descriptor, kind, value, selected = value == abi, locked = true)
            PartKind.SCREEN -> PartChoice(member, descriptor, kind, value,
                selected = densities[value] == screens[descriptor.configForSplit.orEmpty()], locked = true)
            PartKind.LANGUAGE -> PartChoice(member, descriptor, kind, value, selected = language(value.orEmpty()) in wanted)
            PartKind.FEATURE, PartKind.OTHER -> PartChoice(member, descriptor, kind, value)
        }
    }
    return checkPlan(parts)
}

/** Turn an optional part on or off, keeping features and the parts that need them consistent. */
internal fun togglePart(plan: PartPlan, member: String): PartPlan {
    val target = plan.parts.firstOrNull { it.member == member } ?: return plan
    if (target.locked) return plan
    val on = !target.selected
    val features = plan.parts.filter { it.kind == PartKind.FEATURE }.associateBy { it.descriptor.splitName }
    val active = features.filterValues { it.selected }.keys.toMutableSet()
    val name = target.descriptor.splitName
    if (target.kind == PartKind.FEATURE) {
        if (on) {
            val queue = ArrayDeque(listOf(name))
            while (queue.isNotEmpty()) {
                val next = queue.removeFirst()
                if (active.add(next)) features[next]?.descriptor?.requiredFeatures?.forEach(queue::addLast)
            }
        } else {
            active.remove(name)
            var changed = true
            while (changed) changed = active.removeAll { f ->
                features[f]?.descriptor?.requiredFeatures.orEmpty().any { it !in active }
            }
        }
    }
    val parts = plan.parts.map { part ->
        val module = part.descriptor.configForSplit
        when {
            part.kind == PartKind.FEATURE -> part.copy(selected = part.descriptor.splitName in active)
            part.member == member -> part.copy(selected = on && (module.isNullOrEmpty() || module in active))
            else -> part
        }
    }
    return checkPlan(parts)
}

private fun checkPlan(parts: List<PartChoice>): PartPlan {
    val active = parts.filter { it.kind == PartKind.FEATURE && it.selected }.map { it.descriptor.splitName }.toSet()
    // A part made for a feature is only sent when that feature is.
    val consistent = parts.map { part ->
        val module = part.descriptor.configForSplit
        if (part.kind != PartKind.FEATURE && !module.isNullOrEmpty() && module !in active) part.copy(selected = false) else part
    }
    val chosen = consistent.filter { it.selected }.map { it.descriptor }
    try {
        validateSplitIdentityGraph(chosen.map { if (it.configForSplit == "") it.copy(configForSplit = null) else it })
    } catch (e: IllegalArgumentException) {
        throw SetProblem("The parts in this file don't fit together, so Android would refuse them.")
    }
    return PartPlan(consistent, missingParts(chosen))
}

/** Split types the chosen parts say they need but nobody provides, in plain words. */
internal fun missingParts(chosen: List<SplitDescriptor>): List<String> {
    val provided = chosen.flatMap { it.splitTypes }.toSet()
    val missing = chosen.flatMap { it.requiredSplitTypes }.filter { it !in provided }.distinct().map { type ->
        when (type.substringAfterLast("__")) {
            "abi" -> "the part for your processor"
            "density" -> "the part for your screen"
            "language" -> "a language part"
            else -> "a required part"
        }
    }.distinct()
    return if (missing.isEmpty() && chosen.size == 1 && chosen.single().splitsRequired)
        listOf("the other parts of this app") else missing
}
