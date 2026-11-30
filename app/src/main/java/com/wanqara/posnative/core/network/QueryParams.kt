package com.wanqara.posnative.core.network

/**
 * Axios serializes nested params with brackets: `{ filter: { search: "x" } }`
 * becomes `filter[search]=x` and arrays become `include[]=images`. The backend
 * (spatie query builder) expects exactly that, so we build the same keys.
 */
class QueryParams {
    private val list = ArrayList<Pair<String, String>>()
    val entries: List<Pair<String, String>> get() = list

    fun put(key: String, value: Any?): QueryParams {
        if (value != null) list.add(key to value.toString())
        return this
    }

    fun filter(key: String, value: Any?): QueryParams = put("filter[$key]", value)

    fun array(key: String, values: List<String>): QueryParams {
        values.forEach { list.add("$key[]" to it) }
        return this
    }

    companion object {
        fun of(vararg pairs: Pair<String, Any?>): QueryParams =
            QueryParams().also { q -> pairs.forEach { (k, v) -> q.put(k, v) } }
    }
}
