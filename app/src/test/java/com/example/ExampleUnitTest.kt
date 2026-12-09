package com.example

import com.example.model.sanitizeFirestoreDocId
import org.junit.Assert.assertEquals
import org.junit.Test

class ExampleUnitTest {
  @Test
  fun appVersionAndDocIdSanitizationWork() {
    val expectedName = System.getenv("LIXDORA_VERSION_NAME")?.trim()?.takeIf { it.isNotEmpty() } ?: "1.2.1"
    val expectedCode = System.getenv("LIXDORA_VERSION_CODE")?.trim()?.toIntOrNull() ?: 3
    assertEquals("com.aistudio.lixdora.kxvmqr", BuildConfig.APPLICATION_ID)
    assertEquals(expectedName, BuildConfig.VERSION_NAME)
    assertEquals(expectedCode, BuildConfig.VERSION_CODE)
    assertEquals("good-partner_2x1", sanitizeFirestoreDocId("good-partner/2x1"))
  }
}
