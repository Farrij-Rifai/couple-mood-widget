package id.couplemood

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Test
import org.w3c.dom.Element

class FirebaseManifestTest {
    @Test
    fun fidRegistrationApiIsEnabledInTheApplicationManifest() {
        val factory = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
        val document = factory.newDocumentBuilder().parse(File("src/main/AndroidManifest.xml"))
        val application = document.getElementsByTagName("application").item(0) as Element
        val metadata = application.getElementsByTagName("meta-data")
        val android = "http://schemas.android.com/apk/res/android"
        val flags =
            (0 until metadata.length)
                .map { metadata.item(it) as Element }
                .filter {
                    it.getAttributeNS(android, "name") ==
                        "firebase_messaging_installation_id_enabled"
                }
        assertEquals(
            "FCM register()/onRegistered() require exactly one FID opt-in flag",
            1,
            flags.size,
        )
        assertEquals("true", flags.single().getAttributeNS(android, "value"))
    }
}
