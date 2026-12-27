package com.one.backend.avatar

import com.one.backend.model.AvatarCosmeticItemDto
import com.one.backend.model.AvatarLoadoutDto

/**
 * Catálogo central de itens cosméticos do avatar (100% estéticos, sem bônus de XP ou velocidade).
 * Em modo de teste livre (`FREE_TEST_MODE = true`), todos os itens ficam liberados até a definição
 * dos itens que serão vinculados a missões, conquistas ou domínio de Reinos.
 */
object AvatarCosmeticCatalog {
    const val FREE_TEST_MODE: Boolean = true

    const val SLOT_ROAD_BIKE = "road_bike"
    const val SLOT_HELMET = "helmet"
    const val SLOT_JERSEY = "jersey"
    const val SLOT_AURA = "aura"
    const val SLOT_FRAME = "frame"
    const val SLOT_TITLE = "title"

    const val DEFAULT_ROAD_BIKE = "bike_alvorada_marfim"
    const val DEFAULT_HELMET = "helmet_aero_marfim"
    const val DEFAULT_JERSEY = "jersey_viajante_turquesa"
    const val DEFAULT_AURA = "aura_ceu_limpo"
    const val DEFAULT_FRAME = "frame_aprendiz"
    const val DEFAULT_TITLE = "title_ciclista_errante"

    data class CatalogSeed(
        val code: String,
        val slot: String,
        val name: String,
        val description: String,
        val rarity: String,
        val unlockSource: String,
        val sortOrder: Int,
    )

    val items: List<CatalogSeed> = listOf(
        // Road Bikes
        CatalogSeed(
            code = "bike_alvorada_marfim",
            slot = SLOT_ROAD_BIKE,
            name = "Alvorada de Marfim",
            description = "Quadro aero em carbono marfim com filigrana dourada élfica.",
            rarity = "starter",
            unlockSource = "free_test",
            sortOrder = 1,
        ),
        CatalogSeed(
            code = "bike_obsidiana_forja",
            slot = SLOT_ROAD_BIKE,
            name = "Forja de Obsidiana",
            description = "Carbono fosco preto e ouro forjado com runas anãs no garfo.",
            rarity = "rare",
            unlockSource = "free_test",
            sortOrder = 2,
        ),
        CatalogSeed(
            code = "bike_esmeralda_vento",
            slot = SLOT_ROAD_BIKE,
            name = "Vento de Esmeralda",
            description = "Road bike ultraleve verde-esmeralda e prata das estradas da floresta.",
            rarity = "rare",
            unlockSource = "free_test",
            sortOrder = 3,
        ),
        CatalogSeed(
            code = "bike_carmesim_tormenta",
            slot = SLOT_ROAD_BIKE,
            name = "Tormenta Carmesim",
            description = "Geometria aero de sprint em carmesim real e bronze antigo.",
            rarity = "epic",
            unlockSource = "free_test",
            sortOrder = 4,
        ),
        // Capacetes / Elmos Aero
        CatalogSeed(
            code = "helmet_aero_marfim",
            slot = SLOT_HELMET,
            name = "Aero Marfim",
            description = "Capacete aerodinâmico leve com acabamento marfim e dourado.",
            rarity = "starter",
            unlockSource = "free_test",
            sortOrder = 1,
        ),
        CatalogSeed(
            code = "helmet_elmo_obsidiana",
            slot = SLOT_HELMET,
            name = "Elmo de Obsidiana",
            description = "Casco aero preto-fosco gravado com linhas geométricas da montanha.",
            rarity = "rare",
            unlockSource = "free_test",
            sortOrder = 2,
        ),
        CatalogSeed(
            code = "helmet_diadema_elfica",
            slot = SLOT_HELMET,
            name = "Diadema Élfica",
            description = "Adorno prateado sutil inspirado nos viajantes das terras do norte.",
            rarity = "rare",
            unlockSource = "free_test",
            sortOrder = 3,
        ),
        CatalogSeed(
            code = "helmet_coroa_tormenta",
            slot = SLOT_HELMET,
            name = "Coroa da Tormenta",
            description = "Capacete aero carmesim com emblema de asas douradas.",
            rarity = "epic",
            unlockSource = "free_test",
            sortOrder = 4,
        ),
        CatalogSeed(
            code = "helmet_astral_celeste",
            slot = SLOT_HELMET,
            name = "Capacete Astral",
            description = "Pintura azul-noite com detalhes prateados de constelações.",
            rarity = "epic",
            unlockSource = "free_test",
            sortOrder = 5,
        ),
        // Mantos & Uniformes
        CatalogSeed(
            code = "jersey_viajante_turquesa",
            slot = SLOT_JERSEY,
            name = "Manto Turquesa",
            description = "Uniforme aero do viajante com capa leve turquesa e ouro.",
            rarity = "starter",
            unlockSource = "free_test",
            sortOrder = 1,
        ),
        CatalogSeed(
            code = "jersey_forja_carmesim",
            slot = SLOT_JERSEY,
            name = "Manto da Forja",
            description = "Conjunto carmesim e marfim inspirado nas estradas alpinas.",
            rarity = "rare",
            unlockSource = "free_test",
            sortOrder = 2,
        ),
        CatalogSeed(
            code = "jersey_floresta_esmeralda",
            slot = SLOT_JERSEY,
            name = "Túnica Esmeralda",
            description = "Paleta verde-esmeralda com detalhes prateados de folhas.",
            rarity = "rare",
            unlockSource = "free_test",
            sortOrder = 3,
        ),
        CatalogSeed(
            code = "jersey_ouro_real",
            slot = SLOT_JERSEY,
            name = "Uniforme Ouro Real",
            description = "Traje cerimonial marfim e ouro digno de um Mestre de Reino.",
            rarity = "epic",
            unlockSource = "free_test",
            sortOrder = 4,
        ),
        CatalogSeed(
            code = "jersey_noite_astral",
            slot = SLOT_JERSEY,
            name = "Manto Noite Astral",
            description = "Safira profunda com costura luminosa de estrelas do norte.",
            rarity = "epic",
            unlockSource = "free_test",
            sortOrder = 5,
        ),
        // Auras & Clima
        CatalogSeed(
            code = "aura_ceu_limpo",
            slot = SLOT_AURA,
            name = "Céu Limpo",
            description = "Visual limpo destacando a paisagem natural do personagem.",
            rarity = "starter",
            unlockSource = "free_test",
            sortOrder = 1,
        ),
        CatalogSeed(
            code = "aura_petalas_frieren",
            slot = SLOT_AURA,
            name = "Pétalas ao Vento",
            description = "Pétalas azuis e brancas flutuando suavemente pela estrada.",
            rarity = "rare",
            unlockSource = "free_test",
            sortOrder = 2,
        ),
        CatalogSeed(
            code = "aura_fagulhas_forja",
            slot = SLOT_AURA,
            name = "Fagulhas da Forja",
            description = "Brasas douradas sutis subindo em luz de fim de tarde.",
            rarity = "rare",
            unlockSource = "free_test",
            sortOrder = 3,
        ),
        CatalogSeed(
            code = "aura_mana_celeste",
            slot = SLOT_AURA,
            name = "Brisa de Mana",
            description = "Partículas luminosas azul-celeste dançando ao redor do ciclista.",
            rarity = "epic",
            unlockSource = "free_test",
            sortOrder = 4,
        ),
        CatalogSeed(
            code = "aura_poeira_estelar",
            slot = SLOT_AURA,
            name = "Poeira Estelar",
            description = "Brilho dourado crepuscular que envolve o cartão do herói.",
            rarity = "epic",
            unlockSource = "free_test",
            sortOrder = 5,
        ),
        // Molduras
        CatalogSeed(
            code = "frame_aprendiz",
            slot = SLOT_FRAME,
            name = "Moldura do Aprendiz",
            description = "Borda clássica discreta em pergaminho e bronze suave.",
            rarity = "starter",
            unlockSource = "free_test",
            sortOrder = 1,
        ),
        CatalogSeed(
            code = "frame_filigrana_elfica",
            slot = SLOT_FRAME,
            name = "Filigrana Élfica",
            description = "Cantoneiras prateadas e turquesa com traços delicados.",
            rarity = "rare",
            unlockSource = "free_test",
            sortOrder = 2,
        ),
        CatalogSeed(
            code = "frame_ouro_real",
            slot = SLOT_FRAME,
            name = "Aro de Ouro Real",
            description = "Moldura dupla em ouro polido com detalhes de brasão.",
            rarity = "epic",
            unlockSource = "free_test",
            sortOrder = 3,
        ),
        CatalogSeed(
            code = "frame_runica_obsidiana",
            slot = SLOT_FRAME,
            name = "Moldura Rúnica",
            description = "Borda escura de obsidiana com brilho dourado geométrico.",
            rarity = "epic",
            unlockSource = "free_test",
            sortOrder = 4,
        ),
        CatalogSeed(
            code = "frame_soberano_reino",
            slot = SLOT_FRAME,
            name = "Soberano do Reino",
            description = "Moldura imperial carmesim e ouro para grandes conquistadores.",
            rarity = "legendary",
            unlockSource = "free_test",
            sortOrder = 5,
        ),
        // Títulos
        CatalogSeed(
            code = "title_ciclista_errante",
            slot = SLOT_TITLE,
            name = "Ciclista Errante",
            description = "Viajante das estradas abertas em busca de novos horizontes.",
            rarity = "starter",
            unlockSource = "free_test",
            sortOrder = 1,
        ),
        CatalogSeed(
            code = "title_mensageiro_vento",
            slot = SLOT_TITLE,
            name = "Mensageiro do Vento",
            description = "Conhecido pela cadência leve nos longos trechos planos.",
            rarity = "rare",
            unlockSource = "free_test",
            sortOrder = 2,
        ),
        CatalogSeed(
            code = "title_escalador_montanhas",
            slot = SLOT_TITLE,
            name = "Escalador das Montanhas",
            description = "Persistente nas subidas mais íngremes do continente.",
            rarity = "rare",
            unlockSource = "free_test",
            sortOrder = 3,
        ),
        CatalogSeed(
            code = "title_cavaleiro_asfalto",
            slot = SLOT_TITLE,
            name = "Cavaleiro do Asfalto",
            description = "Disciplina e ritmo constante em cada quilômetro percorrido.",
            rarity = "rare",
            unlockSource = "free_test",
            sortOrder = 4,
        ),
        CatalogSeed(
            code = "title_guardiao_estradas",
            slot = SLOT_TITLE,
            name = "Guardião das Estradas",
            description = "Protetor das rotas lendárias entre cidades e vilarejos.",
            rarity = "epic",
            unlockSource = "free_test",
            sortOrder = 5,
        ),
        CatalogSeed(
            code = "title_mestre_reinos",
            slot = SLOT_TITLE,
            name = "Mestre dos Reinos",
            description = "Título honorário dos grandes competidores de rotas.",
            rarity = "legendary",
            unlockSource = "free_test",
            sortOrder = 6,
        ),
    )

    private val byCode: Map<String, CatalogSeed> = items.associateBy { it.code }

    fun defaultLoadout(updatedAtMillis: Long = 0L): AvatarLoadoutDto = AvatarLoadoutDto(
        roadBikeCode = DEFAULT_ROAD_BIKE,
        helmetCode = DEFAULT_HELMET,
        jerseyCode = DEFAULT_JERSEY,
        auraCode = DEFAULT_AURA,
        frameCode = DEFAULT_FRAME,
        titleCode = DEFAULT_TITLE,
        updatedAtMillis = updatedAtMillis,
    )

    fun isValidForSlot(code: String, expectedSlot: String): Boolean =
        byCode[code]?.slot == expectedSlot

    fun toCatalogDtos(unlockedCodes: Set<String> = emptySet()): List<AvatarCosmeticItemDto> =
        items.map { seed ->
            AvatarCosmeticItemDto(
                code = seed.code,
                slot = seed.slot,
                name = seed.name,
                description = seed.description,
                rarity = seed.rarity,
                unlockSource = seed.unlockSource,
                isUnlocked = FREE_TEST_MODE || seed.rarity == "starter" || seed.code in unlockedCodes,
                sortOrder = seed.sortOrder,
            )
        }
}
