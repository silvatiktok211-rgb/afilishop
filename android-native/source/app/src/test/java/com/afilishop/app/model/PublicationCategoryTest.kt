package com.afilishop.app.model

import org.junit.Assert.*
import org.junit.Test

class PublicationCategoryTest {
    private val categories = listOf(
        Category("dance", "Dança"), Category("garden", "Jardinagem"), Category("food", "Culinária"),
    )

    @Test fun ordinaryPostsDoNotRequireCategory() {
        assertNull(resolvePublicationCategory("Meu dia", categories))
        assertFalse(publicationCategoryRequired(null, null))
        assertNull(resolvePublicationCategory("", emptyList(), selectedCategoryId = "old-product-category"))
    }

    @Test fun productTaxonomyIsIndependentFromCaption() {
        assertEquals("garden", resolvePublicationCategory("Dancinha", categories, "garden", "dance", true))
        assertNull(resolvePublicationCategory("Dancinha", categories, hasProduct = true))
        assertTrue(publicationCategoryRequired("product", null))
        assertTrue(publicationCategoryRequired(null, "https://shop.example/product"))
    }

    @Test fun captionsWorkWithoutHashtagsAndWithAccents() {
        assertEquals("dance", resolvePublicationCategory("Minha dancinha de hoje", categories))
        assertEquals("garden", resolvePublicationCategory("Aprendendo JARDINAGEM!", categories))
        assertEquals("dance", resolvePublicationCategory("#DANÇA", categories))
    }

    @Test fun anyAvailableCategoryCanMatchNaturalDescription() {
        assertEquals("astronomy", resolvePublicationCategory("Amo astronomia", listOf(Category("astronomy", "Astronomia"))))
        assertEquals("craft", resolvePublicationCategory("Meu artesanato", listOf(Category("craft", "Artesanato"))))
    }

    @Test fun mixedAndUnknownSubjectsDoNotForceCategory() {
        assertNull(resolvePublicationCategory("Dança e culinária", categories))
        assertNull(resolvePublicationCategory("Assunto desconhecido", categories))
        assertNull(resolvePublicationCategory("redança", categories))
    }

    @Test fun topicVariantsShareSignalsAndVocabularyIsOpen() {
        assertEquals(descriptionTopicSignals("dancinha"), descriptionTopicSignals("coreografia"))
        assertTrue(descriptionKeywordSignals("Astronomia e jardinagem").containsAll(listOf("astronomia", "jardinagem")))
        assertEquals(descriptionKeywordSignals("telescópios"), descriptionKeywordSignals("telescópio"))
        assertEquals(listOf("jardinagem"), descriptionKeywordSignals("jardinagem jardinagem jardinagem"))
        assertEquals(listOf("banco:jardim"), descriptionPhraseSignals("banco de jardim"))
    }

    @Test fun naturalPluralDescriptionsMatchAnyCatalogLabelWithoutHashtag() {
        assertEquals("garden", resolvePublicationCategory("Meus jardins", listOf(Category("garden", "Jardim"))))
        assertEquals("flowers", resolvePublicationCategory("Cultivando flores", listOf(Category("flowers", "Flor"))))
        assertEquals("animals", resolvePublicationCategory("Fotos de animais", listOf(Category("animals", "Animal"))))
        assertNull(resolvePublicationCategory("Jardins e animais", listOf(Category("garden", "Jardim"), Category("animals", "Animal"))))
    }

    @Test fun generalWordingAndRepetitionDoNotDrownTheSubject() {
        assertEquals(listOf("astronomia"), descriptionKeywordSignals("Minha nova astronomia hoje, astronomia astronomia"))
        assertEquals(listOf("pc", "gamer", "ia", "3d"), descriptionKeywordSignals("Meu PC gamer com IA e 3D"))
        assertEquals(descriptionPhraseSignals("telescópios para jardins"), descriptionPhraseSignals("telescópio no jardim"))
        assertEquals(listOf("tenis", "virus"), descriptionKeywordSignals("tênis e vírus"))
    }
}
