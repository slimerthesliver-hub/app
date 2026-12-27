package com.one.app.domain.avatar

enum class CosmeticSlot(
    val storageKey: String,
    val displayName: String,
) {
    ROAD_BIKE(storageKey = "road_bike", displayName = "Road Bike"),
    HELMET(storageKey = "helmet", displayName = "Capacete"),
    JERSEY(storageKey = "jersey", displayName = "Uniforme"),
    AURA(storageKey = "aura", displayName = "Aura"),
    FRAME(storageKey = "frame", displayName = "Moldura"),
    TITLE(storageKey = "title", displayName = "Título");

    companion object {
        fun fromStorageKey(key: String?): CosmeticSlot? =
            entries.firstOrNull { it.storageKey.equals(key?.trim(), ignoreCase = true) }
    }
}

enum class CosmeticRarity(
    val storageKey: String,
    val displayName: String,
) {
    STARTER(storageKey = "starter", displayName = "Inicial"),
    RARE(storageKey = "rare", displayName = "Raro"),
    EPIC(storageKey = "epic", displayName = "Épico"),
    LEGENDARY(storageKey = "legendary", displayName = "Lendário");

    companion object {
        fun fromStorageKey(key: String?): CosmeticRarity =
            entries.firstOrNull { it.storageKey.equals(key?.trim(), ignoreCase = true) } ?: STARTER
    }
}

data class AvatarCosmeticItem(
    val code: String,
    val slot: CosmeticSlot,
    val name: String,
    val description: String,
    val rarity: CosmeticRarity,
    val unlockSource: String = "free_test",
    val isUnlocked: Boolean = true,
    val sortOrder: Int = 0,
)

data class AvatarLoadout(
    val roadBikeCode: String = AvatarCatalogDefaults.DEFAULT_ROAD_BIKE,
    val helmetCode: String = AvatarCatalogDefaults.DEFAULT_HELMET,
    val jerseyCode: String = AvatarCatalogDefaults.DEFAULT_JERSEY,
    val auraCode: String = AvatarCatalogDefaults.DEFAULT_AURA,
    val frameCode: String = AvatarCatalogDefaults.DEFAULT_FRAME,
    val titleCode: String = AvatarCatalogDefaults.DEFAULT_TITLE,
    val updatedAtMillis: Long = 0L,
) {
    fun equippedCodeFor(slot: CosmeticSlot): String = when (slot) {
        CosmeticSlot.ROAD_BIKE -> roadBikeCode
        CosmeticSlot.HELMET -> helmetCode
        CosmeticSlot.JERSEY -> jerseyCode
        CosmeticSlot.AURA -> auraCode
        CosmeticSlot.FRAME -> frameCode
        CosmeticSlot.TITLE -> titleCode
    }

    fun withEquipped(slot: CosmeticSlot, code: String, updatedAtMillis: Long = this.updatedAtMillis): AvatarLoadout =
        when (slot) {
            CosmeticSlot.ROAD_BIKE -> copy(roadBikeCode = code, updatedAtMillis = updatedAtMillis)
            CosmeticSlot.HELMET -> copy(helmetCode = code, updatedAtMillis = updatedAtMillis)
            CosmeticSlot.JERSEY -> copy(jerseyCode = code, updatedAtMillis = updatedAtMillis)
            CosmeticSlot.AURA -> copy(auraCode = code, updatedAtMillis = updatedAtMillis)
            CosmeticSlot.FRAME -> copy(frameCode = code, updatedAtMillis = updatedAtMillis)
            CosmeticSlot.TITLE -> copy(titleCode = code, updatedAtMillis = updatedAtMillis)
        }

    companion object {
        val DEFAULT = AvatarLoadout()
    }
}

data class AvatarOverview(
    val freeTestMode: Boolean = AvatarCatalogDefaults.FREE_TEST_MODE,
    val loadout: AvatarLoadout = AvatarLoadout.DEFAULT,
    val catalog: List<AvatarCosmeticItem> = AvatarCatalogDefaults.items,
)

sealed interface AvatarSyncResult {
    data object Synced : AvatarSyncResult
    data object SavedLocallyOnly : AvatarSyncResult
    data class Error(val message: String) : AvatarSyncResult
}

/**
 * Catálogo padrão offline-first (espelha o catálogo do backend).
 * Todos os cosméticos são 100% estéticos, sem impacto em XP, velocidade ou vantagem racial.
 */
object AvatarCatalogDefaults {
    const val FREE_TEST_MODE: Boolean = true

    const val DEFAULT_ROAD_BIKE = "bike_alvorada_marfim"
    const val DEFAULT_HELMET = "helmet_aero_marfim"
    const val DEFAULT_JERSEY = "jersey_viajante_turquesa"
    const val DEFAULT_AURA = "aura_ceu_limpo"
    const val DEFAULT_FRAME = "frame_aprendiz"
    const val DEFAULT_TITLE = "title_ciclista_errante"

    val items: List<AvatarCosmeticItem> = listOf(
        // Road Bikes
        AvatarCosmeticItem("bike_alvorada_marfim", CosmeticSlot.ROAD_BIKE, "Alvorada de Marfim", "Quadro aero em carbono marfim com filigrana dourada élfica.", CosmeticRarity.STARTER, "free_test", true, 1),
        AvatarCosmeticItem("bike_obsidiana_forja", CosmeticSlot.ROAD_BIKE, "Forja de Obsidiana", "Carbono fosco preto e ouro forjado com runas anãs no garfo.", CosmeticRarity.RARE, "free_test", true, 2),
        AvatarCosmeticItem("bike_esmeralda_vento", CosmeticSlot.ROAD_BIKE, "Vento de Esmeralda", "Road bike ultraleve verde-esmeralda e prata das estradas da floresta.", CosmeticRarity.RARE, "free_test", true, 3),
        AvatarCosmeticItem("bike_carmesim_tormenta", CosmeticSlot.ROAD_BIKE, "Tormenta Carmesim", "Geometria aero de sprint em carmesim real e bronze antigo.", CosmeticRarity.EPIC, "free_test", true, 4),
        // Capacetes
        AvatarCosmeticItem("helmet_aero_marfim", CosmeticSlot.HELMET, "Aero Marfim", "Capacete aerodinâmico leve com acabamento marfim e dourado.", CosmeticRarity.STARTER, "free_test", true, 1),
        AvatarCosmeticItem("helmet_elmo_obsidiana", CosmeticSlot.HELMET, "Elmo de Obsidiana", "Casco aero preto-fosco gravado com linhas geométricas da montanha.", CosmeticRarity.RARE, "free_test", true, 2),
        AvatarCosmeticItem("helmet_diadema_elfica", CosmeticSlot.HELMET, "Diadema Élfica", "Adorno prateado sutil inspirado nos viajantes das terras do norte.", CosmeticRarity.RARE, "free_test", true, 3),
        AvatarCosmeticItem("helmet_coroa_tormenta", CosmeticSlot.HELMET, "Coroa da Tormenta", "Capacete aero carmesim com emblema de asas douradas.", CosmeticRarity.EPIC, "free_test", true, 4),
        AvatarCosmeticItem("helmet_astral_celeste", CosmeticSlot.HELMET, "Capacete Astral", "Pintura azul-noite com detalhes prateados de constelações.", CosmeticRarity.EPIC, "free_test", true, 5),
        // Uniformes & Mantos
        AvatarCosmeticItem("jersey_viajante_turquesa", CosmeticSlot.JERSEY, "Manto Turquesa", "Uniforme aero do viajante com capa leve turquesa e ouro.", CosmeticRarity.STARTER, "free_test", true, 1),
        AvatarCosmeticItem("jersey_forja_carmesim", CosmeticSlot.JERSEY, "Manto da Forja", "Conjunto carmesim e marfim inspirado nas estradas alpinas.", CosmeticRarity.RARE, "free_test", true, 2),
        AvatarCosmeticItem("jersey_floresta_esmeralda", CosmeticSlot.JERSEY, "Túnica Esmeralda", "Paleta verde-esmeralda com detalhes prateados de folhas.", CosmeticRarity.RARE, "free_test", true, 3),
        AvatarCosmeticItem("jersey_ouro_real", CosmeticSlot.JERSEY, "Uniforme Ouro Real", "Traje cerimonial marfim e ouro digno de um Mestre de Reino.", CosmeticRarity.EPIC, "free_test", true, 4),
        AvatarCosmeticItem("jersey_noite_astral", CosmeticSlot.JERSEY, "Manto Noite Astral", "Safira profunda com costura luminosa de estrelas do norte.", CosmeticRarity.EPIC, "free_test", true, 5),
        // Auras
        AvatarCosmeticItem("aura_ceu_limpo", CosmeticSlot.AURA, "Céu Limpo", "Visual limpo destacando a paisagem natural do personagem.", CosmeticRarity.STARTER, "free_test", true, 1),
        AvatarCosmeticItem("aura_petalas_frieren", CosmeticSlot.AURA, "Pétalas ao Vento", "Pétalas azuis e brancas flutuando suavemente pela estrada.", CosmeticRarity.RARE, "free_test", true, 2),
        AvatarCosmeticItem("aura_fagulhas_forja", CosmeticSlot.AURA, "Fagulhas da Forja", "Brasas douradas sutis subindo em luz de fim de tarde.", CosmeticRarity.RARE, "free_test", true, 3),
        AvatarCosmeticItem("aura_mana_celeste", CosmeticSlot.AURA, "Brisa de Mana", "Partículas luminosas azul-celeste dançando ao redor do ciclista.", CosmeticRarity.EPIC, "free_test", true, 4),
        AvatarCosmeticItem("aura_poeira_estelar", CosmeticSlot.AURA, "Poeira Estelar", "Brilho dourado crepuscular que envolve o cartão do herói.", CosmeticRarity.EPIC, "free_test", true, 5),
        // Molduras
        AvatarCosmeticItem("frame_aprendiz", CosmeticSlot.FRAME, "Moldura do Aprendiz", "Borda clássica discreta em pergaminho e bronze suave.", CosmeticRarity.STARTER, "free_test", true, 1),
        AvatarCosmeticItem("frame_filigrana_elfica", CosmeticSlot.FRAME, "Filigrana Élfica", "Cantoneiras prateadas e turquesa com traços delicados.", CosmeticRarity.RARE, "free_test", true, 2),
        AvatarCosmeticItem("frame_ouro_real", CosmeticSlot.FRAME, "Aro de Ouro Real", "Moldura dupla em ouro polido com detalhes de brasão.", CosmeticRarity.EPIC, "free_test", true, 3),
        AvatarCosmeticItem("frame_runica_obsidiana", CosmeticSlot.FRAME, "Moldura Rúnica", "Borda escura de obsidiana com brilho dourado geométrico.", CosmeticRarity.EPIC, "free_test", true, 4),
        AvatarCosmeticItem("frame_soberano_reino", CosmeticSlot.FRAME, "Soberano do Reino", "Moldura imperial carmesim e ouro para grandes conquistadores.", CosmeticRarity.LEGENDARY, "free_test", true, 5),
        // Títulos
        AvatarCosmeticItem("title_ciclista_errante", CosmeticSlot.TITLE, "Ciclista Errante", "Viajante das estradas abertas em busca de novos horizontes.", CosmeticRarity.STARTER, "free_test", true, 1),
        AvatarCosmeticItem("title_mensageiro_vento", CosmeticSlot.TITLE, "Mensageiro do Vento", "Conhecido pela cadência leve nos longos trechos planos.", CosmeticRarity.RARE, "free_test", true, 2),
        AvatarCosmeticItem("title_escalador_montanhas", CosmeticSlot.TITLE, "Escalador das Montanhas", "Persistente nas subidas mais íngremes do continente.", CosmeticRarity.RARE, "free_test", true, 3),
        AvatarCosmeticItem("title_cavaleiro_asfalto", CosmeticSlot.TITLE, "Cavaleiro do Asfalto", "Disciplina e ritmo constante em cada quilômetro percorrido.", CosmeticRarity.RARE, "free_test", true, 4),
        AvatarCosmeticItem("title_guardiao_estradas", CosmeticSlot.TITLE, "Guardião das Estradas", "Protetor das rotas lendárias entre cidades e vilarejos.", CosmeticRarity.EPIC, "free_test", true, 5),
        AvatarCosmeticItem("title_mestre_reinos", CosmeticSlot.TITLE, "Mestre dos Reinos", "Título honorário dos grandes competidores de rotas.", CosmeticRarity.LEGENDARY, "free_test", true, 6),
    )

    private val byCode: Map<String, AvatarCosmeticItem> = items.associateBy { it.code }

    fun findByCode(code: String): AvatarCosmeticItem? = byCode[code]
}
