package com.afilishop.app.data

import com.afilishop.app.model.Category
import com.afilishop.app.model.HomePayload
import com.afilishop.app.model.Product
import com.afilishop.app.model.SocialVideo

/** Catálogo visual mínimo preservado do APK para builds sem backend configurado. */
internal object DemoData {
    private const val IMAGE_A =
        "https://images.unsplash.com/photo-1523275335684-37898b6baf30?w=900&q=80"
    private const val IMAGE_B =
        "https://images.unsplash.com/photo-1542291026-7eec264c27ff?w=900&q=80"
    private const val IMAGE_C =
        "https://images.unsplash.com/photo-1495474472287-4d71bcdd2085?w=900&q=80"
    private const val IMAGE_D =
        "https://images.unsplash.com/photo-1505740420928-5e560c06d30e?w=900&q=80"

    val home = HomePayload(
        products = listOf(
            Product(
                id = "demo-watch",
                title = "Relógio inteligente com monitoramento",
                price = 189.9,
                imageUrl = IMAGE_A,
                oldPrice = 249.9,
                discountPercentage = 24.0,
                freeShipping = true,
                affiliateUrl = "https://mercadolivre.com.br/",
            ),
            Product(
                id = "demo-shoe",
                title = "Tênis casual urbano edição especial",
                price = 219.9,
                imageUrl = IMAGE_B,
                oldPrice = 299.9,
                discountPercentage = 27.0,
                freeShipping = true,
                affiliateUrl = "https://mercadolivre.com.br/",
            ),
            Product(
                id = "demo-coffee",
                title = "Cafeteira compacta para espresso",
                price = 329.0,
                imageUrl = IMAGE_C,
                freeShipping = true,
                affiliateUrl = "https://mercadolivre.com.br/",
            ),
            Product(
                id = "demo-headphone",
                title = "Fone Bluetooth com cancelamento de ruído",
                price = 159.9,
                imageUrl = IMAGE_D,
                oldPrice = 199.9,
                discountPercentage = 20.0,
                affiliateUrl = "https://mercadolivre.com.br/",
            ),
        ),
        categories = listOf(
            Category("1", "Eletrônicos", "eletronicos", "devices"),
            Category("2", "Casa", "casa", "home"),
            Category("3", "Moda", "moda", "checkroom"),
            Category("4", "Beleza", "beleza", "face"),
            Category("5", "Ofertas", "ofertas", "local_offer"),
        ),
    )

    val videos = listOf(
        SocialVideo(
            id = "demo-video-1",
            videoUrl = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerEscapes.mp4",
            caption = "Achados que valem a pena hoje",
            likesCount = 128,
            commentsCount = 14,
        ),
        SocialVideo(
            id = "demo-video-2",
            videoUrl = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerFun.mp4",
            caption = "Oferta selecionada pelos nossos criadores",
            likesCount = 92,
            commentsCount = 8,
        ),
    )
}
