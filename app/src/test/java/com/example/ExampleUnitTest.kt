package com.example

import com.example.model.sanitizeFirestoreDocId
import org.junit.Assert.assertEquals
import org.junit.Test

class ExampleUnitTest {
  @Test
  fun appVersionAndDocIdSanitizationWork() {
    assertEquals("com.aistudio.lixdora.kxvmqr", BuildConfig.APPLICATION_ID)
    assertEquals("1.1.0", BuildConfig.VERSION_NAME)
    assertEquals(2, BuildConfig.VERSION_CODE)
    assertEquals("good-partner_2x1", sanitizeFirestoreDocId("good-partner/2x1"))
  }
}
