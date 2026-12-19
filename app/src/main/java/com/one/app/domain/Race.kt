package com.one.app.domain

/**
 * Raças jogáveis disponíveis na criação inicial do personagem.
 * Nesta versão, cada raça define apenas identidade narrativa (sem modificadores numéricos).
 */
enum class Race(
    val storageKey: String,
    val displayName: String,
    val description: String,
) {
    ANAO(
        storageKey = "anao",
        displayName = "Anão",
        description = "Baixo e largo, feito de músculo e teimosia. Pele espessa, barba trançada com anéis de metal que marcam feitos e linhagem, mãos calejadas de martelo e forja. Vive em cidades escavadas na pedra, onde o eco substitui o céu. Valoriza mais a palavra dada do que qualquer contrato escrito: um anão que promete, cumpre, nem que leve três gerações. Enxerga no escuro, resiste a veneno e magia, e não recua de uma briga quando o assunto é o clã. Em troca, demora a perdoar, desconfia do novo e carrega rancores como quem carrega ouro — com cuidado e para sempre.",
    ),
    ELFO(
        storageKey = "elfo",
        displayName = "Elfo",
        description = "Esguio, alto, orelhas longas e olhos que parecem guardar luz de outra estação. Vive séculos, e isso muda tudo: pensa em décadas como humanos pensam em semanas, o que o torna paciente até demais. Domina arco, magia e leitura de silêncios. Suas cidades crescem dentro das árvores, sem cortar nada, e seus conselhos duram mais que os reinos que os pedem. O lado difícil é o distanciamento: um elfo pode tratar uma tragédia humana como um episódio curioso, e essa frieza machuca mais que qualquer flecha.",
    ),
    ORC(
        storageKey = "orc",
        displayName = "Orc",
        description = "Alto, ombros largos, presas visíveis e pele em tons de verde, cinza ou ferrugem. Corpo feito para resistir: cicatriza rápido, aguenta frio, fome e dor que derrubariam qualquer outro. A fama de bárbaro é meia verdade — a organização em clãs é rígida, com hierarquia por competência e não por sangue. Respeita força, mas força de caráter também conta. Quando um orc se alia, vira muralha; quando se ofende, vira guerra. A dificuldade está no excesso: intensidade em tudo, inclusive na hora errada.",
    ),
    HUMANO(
        storageKey = "humano",
        displayName = "Humano",
        description = "Vive pouco e por isso tenta tudo. Sem habilidade natural que se destaque, compensa com adaptação: aprende qualquer ofício, negocia com qualquer povo e prospera onde anão, elfo e orc desistiriam. Funda cidades, quebra acordos antigos, inventa máquinas e esquece lendas. É a raça que mais muda o mundo, para o bem e para o mal. O preço é a pressa — decisões tomadas em uma vida curta raramente consideram as consequências da próxima geração.",
    );

    fun displayNameFor(gender: CharacterGender): String = when (this) {
        ANAO -> if (gender == CharacterGender.FEMININO) "Anã" else "Anão"
        ELFO -> if (gender == CharacterGender.FEMININO) "Elfa" else "Elfo"
        ORC -> "Orc"
        HUMANO -> if (gender == CharacterGender.FEMININO) "Humana" else "Humano"
    }

    companion object {
        fun fromStorageKey(key: String): Race =
            entries.firstOrNull { it.storageKey == key }
                ?: error("Unknown race storage key: $key")
    }
}
