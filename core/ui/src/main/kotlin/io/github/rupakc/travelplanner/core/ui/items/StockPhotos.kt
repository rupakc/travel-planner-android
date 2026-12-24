package io.github.rupakc.travelplanner.core.ui.items

import java.net.URI

/** Brand names that identify a stock photo library anywhere in a host name (same list as the web's `stockPhotos.js`). */
private val STOCK_BRANDS =
    listOf(
        "agefotostock",
        "alamy",
        "bigstock",
        "bridgemanimages",
        "canstockphoto",
        "colourbox",
        "crushpixel",
        "depositphotos",
        "dreamstime",
        "featurepics",
        "focusedcollection",
        "fotolia",
        "fotosearch",
        "freepik",
        "gettyimages",
        "gograph",
        "imago-images",
        "istockphoto",
        "masterfile",
        "mauritius-images",
        "photocase",
        "photoshelter",
        "picfair",
        "pixtastock",
        "plainpicture",
        "robertharding",
        "sciencephoto",
        "shutterstock",
        "stockfood",
        "stockfresh",
        "stocklib",
        "stockphoto",
        "stocksy",
        "superstock",
        "vectorstock",
        "vecteezy",
        "westend61",
    )

private val STOCK_DOMAINS =
    listOf(
        "123rf.com",
        "500px.com",
        "500px.org",
        "adobestock.com",
        "apimages.com",
        "dissolve.com",
        "epa.eu",
        "eyeem.com",
        "fineartamerica.com",
        "ftcdn.net",
        "lookphotos.com",
        "offset.com",
        "photo-ac.com",
        "pixels.com",
        "pond5.com",
        "reutersconnect.com",
        "stock.adobe.com",
        "viewbug.com",
    )

/** Whether [url] is on a stock library's site: its public pictures carry a watermark, so none is ever shown. */
fun isStockPhotoUrl(url: String?): Boolean {
    val host = url?.let { runCatching { URI(it.trim().replace(" ", "%20")).host }.getOrNull() }?.lowercase()?.trimEnd('.') ?: return false
    return STOCK_BRANDS.any { it in host } || STOCK_DOMAINS.any { host == it || host.endsWith(".$it") }
}
