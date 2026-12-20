package com.example.data.model

enum class ReadingSyncMode(
    val displayName: String,
    val shortDescription: String,
    val detailedDescription: String
) {
    AUTOMATICA(
        displayName = "Automática",
        shortDescription = "Avanza páginas con la voz",
        detailedDescription = "La página avanza automáticamente al terminar de narrarse el texto de la página actual."
    ),
    MANUAL(
        displayName = "Manual",
        shortDescription = "Control manual de páginas",
        detailedDescription = "La voz continúa la lectura, pero tú tienes el control total para cambiar de página libremente."
    ),
    SEGUIR_NARRACION(
        displayName = "Seguir narración",
        shortDescription = "Mantiene visible la voz",
        detailedDescription = "El lector mantiene siempre visible la página del fragmento que se está narrando en tiempo real."
    )
}
