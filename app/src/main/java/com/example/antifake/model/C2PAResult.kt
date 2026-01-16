package com.example.antifake.model

/**
 * Результат анализа наличия признаков происхождения (C2PA и др.)
 */
sealed class C2PAResult {

    /**
     * Маркеры обнаружены
     */
    data class Found(
        val sources: Set<Source>,
        val count: Int
    ) : C2PAResult()

    /**
     * Маркеры не обнаружены
     */
    object NotFound : C2PAResult()

    /**
     * Ошибка анализа
     */
    data class Error(val message: String) : C2PAResult()

    /**
     * Источники обнаруженных маркеров
     */
    enum class Source {
        UUID_BOX,
        META_BOX
    }
}
