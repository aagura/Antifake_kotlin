package com.example.antifake.model

/**
 * Слабые индикаторы возможного AI-происхождения
 */
sealed class WeakIndicator(
    val description: String
) {

    object BeamBox : WeakIndicator(
        description = "Нестандартный MP4 box 'beam', часто встречается в AI-генераторах"
    )

    object MetaBox : WeakIndicator(
        description = "Наличие meta-блока без стандартной XMP/C2PA структуры"
    )

    object UuidBox : WeakIndicator(
        description = "UUID box без зарегистрированного C2PA payload"
    )
}
