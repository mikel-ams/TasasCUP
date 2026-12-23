package com.example.domain.model


/** SemVer precedence excludes metadata. Numeric core overflow is rejected; prerelease
 * numbers are compared by length and lexically, without integer conversion. */
internal data class ReleaseVersion(
    val major: Int, val minor: Int, val patch: Int,
    val pre: List<String> = emptyList(), val metadata: List<String> = emptyList()
) : Comparable<ReleaseVersion> {
    val name: String get() = "$major.$minor.$patch" +
        (if (pre.isEmpty()) "" else "-" + pre.joinToString(".")) +
        (if (metadata.isEmpty()) "" else "+" + metadata.joinToString("."))
    override fun compareTo(other: ReleaseVersion): Int {
        compareValuesBy(this, other, { it.major }, { it.minor }, { it.patch }).let { if (it != 0) return it }
        if (pre.isEmpty() || other.pre.isEmpty()) return pre.isEmpty().compareTo(other.pre.isEmpty())
        for (i in 0 until minOf(pre.size, other.pre.size)) {
            val a = pre[i]; val b = other.pre[i]
            val an = a.all { it in '0'..'9' }; val bn = b.all { it in '0'..'9' }
            val cmp = when {
                an && bn -> a.length.compareTo(b.length).takeIf { it != 0 } ?: a.compareTo(b)
                an != bn -> if (an) -1 else 1
                else -> a.compareTo(b)
            }
            if (cmp != 0) return cmp
        }
        return pre.size.compareTo(other.pre.size)
    }
    companion object {
        private val pattern = Regex("""(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)(?:-([0-9A-Za-z-]+(?:\.[0-9A-Za-z-]+)*))?(?:\+([0-9A-Za-z-]+(?:\.[0-9A-Za-z-]+)*))?""")
        fun parse(value: String): ReleaseVersion? {
            val m = pattern.matchEntire(value) ?: return null
            val pre = m.groupValues[4].takeIf(String::isNotEmpty)?.split('.') ?: emptyList()
            if (pre.any { it.length > 1 && it[0] == '0' && it.all { c -> c in '0'..'9' } }) return null
            return ReleaseVersion(m.groupValues[1].toIntOrNull() ?: return null,
                m.groupValues[2].toIntOrNull() ?: return null, m.groupValues[3].toIntOrNull() ?: return null,
                pre, m.groupValues[5].takeIf(String::isNotEmpty)?.split('.') ?: emptyList())
        }
    }
}
