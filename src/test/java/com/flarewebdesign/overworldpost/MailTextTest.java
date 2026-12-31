package com.flarewebdesign.overworldpost;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import org.junit.jupiter.api.Test;

/** Checks text limits, formatting and recipient matching without starting a server. */
class MailTextTest {
    @Test
    void bedrockFieldsKeepAllCharactersAndLeaveRoomToContinue() {
        String body = "a".repeat(99) + "🟢" + " b ".repeat(286) + "!";
        assertThat(body).hasSize(960);
        var parts = MailText.bedrockParts(body);
        assertThat(parts)
                .hasSize(10)
                .allSatisfy(part -> assertThat(part.length()).isLessThanOrEqualTo(100));
        assertThat(parts.get(1)).startsWith("🟢");
        assertThat(String.join("", parts)).isEqualTo(body);
        assertThat(MailText.bedrockParts("")).hasSize(10).containsOnly("");
        assertThatIllegalArgumentException().isThrownBy(() -> MailText.bedrockParts(body + "!"));
    }

    @Test
    void acceptsFullLengthInputsAndRejectsOneMoreUnit() {
        String subject = "s".repeat(60);
        String body = "🟢".repeat(480);
        assertThat(MailText.valid(subject, body)).isTrue();
        assertThat(MailText.valid(subject + "s", body)).isFalse();
        assertThat(MailText.valid(subject, body + "x")).isFalse();
    }

    @Test
    void rejectsFormattingAndRendersOldLettersAsPlainText() {
        assertThat(MailText.valid("\u00a7cSystem", "Hello")).isFalse();
        assertThat(MailText.valid("Hello", "text\n\u00a7ksecret")).isFalse();
        assertThat(MailText.replySubject("\u00a7aGreen")).doesNotContain("\u00a7");
        assertThat(MailText.valid("Cafe", "See you at sunset!")).isTrue();
    }

    @Test
    void onlyBodyCanContainLineBreaks() {
        assertThat(MailText.valid("Post", "Line one\nLine two")).isTrue();
        assertThat(MailText.valid("Bad\nsubject", "")).isFalse();
        assertThat(MailText.valid("Bad\rsubject", "")).isFalse();
    }

    @Test
    void supportsSingleLineMailAndReplyChains() {
        assertThat(MailText.subject("Greetings")).isEqualTo("Greetings");
        assertThat(MailText.replySubject("Visit\nAt sunset")).isEqualTo("Re: Visit");
        assertThat(MailText.replySubject("Re: Visit\r\nYes")).isEqualTo("Re: Visit");
        assertThat(MailText.replySubject("x".repeat(60))).hasSize(60).endsWith("…");
    }

    @Test
    void truncatesWithoutSplittingAnEmojiOrExceedingTheBudget() {
        assertThat(MailText.shorten("a🟢b", 3)).isEqualTo("a…");
        assertThat(MailText.shorten("a🟢b", 4)).isEqualTo("a🟢b");
        assertThat(MailText.shorten("ab", 1)).isEqualTo("…");
        assertThatIllegalArgumentException().isThrownBy(() -> MailText.shorten("a", 0));
    }

    @Test
    void matchesJavaAndFloodgatePrefixesOnly() {
        assertThat(MailText.matchesRecipient("Jules", "jU")).isTrue();
        assertThat(MailText.matchesRecipient(".Jules", "ju")).isTrue();
        assertThat(MailText.matchesRecipient(".Jules", ".Ju")).isTrue();
        assertThat(MailText.matchesRecipient("Jules", ".Ju")).isFalse();
        assertThat(MailText.matchesRecipient("Jules", "ules")).isFalse();
    }
}
