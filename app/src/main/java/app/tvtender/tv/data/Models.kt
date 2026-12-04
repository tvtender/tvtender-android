package app.tvtender.tv.data

data class Category(val id: String, val name: String, val count: Int)

data class Programme(val title: String, val start: String, val end: String, val progress: Float)

data class Channel(
    val id: Int,
    val number: Int,
    val name: String,
    val categoryId: String,
    val now: Programme? = null,
    val next: Programme? = null,
    val favourite: Boolean = false,
    val logo: String? = null,
)
