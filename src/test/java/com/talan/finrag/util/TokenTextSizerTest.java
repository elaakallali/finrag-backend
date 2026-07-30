package com.talan.finrag.util;

import com.knuddels.jtokkit.Encodings;
import com.knuddels.jtokkit.api.Encoding;
import com.knuddels.jtokkit.api.EncodingType;
import com.talan.finrag.dto.ChunkingConfig;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class TokenTextSizerTest {

    private static final Encoding ENCODING =
            Encodings.newDefaultEncodingRegistry().getEncoding(EncodingType.CL100K_BASE);

    private final TokenTextSizer tokenTextSizer = new TokenTextSizer();

    @Test
    void toMaxChars_matchesRealTokenizerMeasurement_notAFlatFourCharsPerTokenGuess() {
        // Le ratio caractères/token réel (BPE) dépend du contenu et n'est pas une constante fixe
        // (mesuré ~13,5 sur un rapport financier réel, contre l'ancienne hypothèse de 4). On
        // vérifie ici que toMaxChars() applique bien le ratio mesuré par jtokkit sur l'échantillon
        // donné, plutôt qu'une constante indépendante du contenu.
        String sample = ("Le résultat net de l'exercice 2025 s'élève à 713 591 euros, en hausse de 16% "
                + "par rapport à 2024, porté par une croissance du chiffre d'affaires. ").repeat(15);
        int sampleTokenCount = ENCODING.countTokens(sample);
        double expectedCharsPerToken = (double) sample.length() / sampleTokenCount;

        ChunkingConfig config = new ChunkingConfig(800);
        int maxChars = tokenTextSizer.toMaxChars(config, sample);

        assertThat(maxChars).isEqualTo((int) Math.round(800 * expectedCharsPerToken));
        // Ce texte est plus dense en tokens que l'hypothèse de 4 chars/token (prose française avec
        // accents et chiffres) : le ratio réel mesuré est inférieur à 4, la conversion doit donc
        // donner MOINS de caractères que l'ancienne constante fixe (800*4=3200) l'aurait fait.
        assertThat(expectedCharsPerToken).isLessThan(4.0);
        assertThat(maxChars).isLessThan(3200);
    }

    @Test
    void toMaxChars_withBlankSample_fallsBackToDefaultRatio() {
        ChunkingConfig config = new ChunkingConfig(800);

        int maxChars = tokenTextSizer.toMaxChars(config, "");

        assertThat(maxChars).isEqualTo(3200);
    }

    @Test
    void toMaxTableLines_isAtLeastTheConfiguredMinimum() {
        ChunkingConfig config = new ChunkingConfig(1);

        int maxLines = tokenTextSizer.toMaxTableLines(config, "");

        assertThat(maxLines).isGreaterThanOrEqualTo(3);
    }

    @Test
    void toOverlapTableLines_isProportionalToOverlapRatio() {
        ChunkingConfig config = new ChunkingConfig(800, 0.2);

        int maxLines = tokenTextSizer.toMaxTableLines(config, "");
        int overlapLines = tokenTextSizer.toOverlapTableLines(config, "");

        assertThat(overlapLines).isEqualTo(Math.round(maxLines * 0.2f));
    }
}
