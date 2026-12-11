package app.burrow.core.model

interface MetadataProvider {
    val id: String

    suspend fun catalogue(catalogue: Catalogue, page: Int = 1): CataloguePage

    suspend fun search(query: String, page: Int = 1): CataloguePage

    suspend fun details(key: String): Work

    suspend fun series(key: String): LiterarySeries
}
