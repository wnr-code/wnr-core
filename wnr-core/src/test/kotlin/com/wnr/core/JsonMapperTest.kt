/**
 * Nama File    : JsonMapperTest.kt
 * Versi        : v3.0.0-StrictTestifyX
 * Dibuat Oleh  : wnr-code (https://github.com/wnr-code)
 * Pengembang   : AEP
 * Dibantu oleh : Intelligent AI Development Supreme AI-X
 *
 * Deskripsi    :
 * Unit test untuk validasi JSON ↔ Model dengan pengujian lengkap:
 * - Validasi struktur dan parsing
 * - Round-trip model ↔ JSON
 * - Error case: tipe salah, field hilang, format rusak
 * - List model dan nested object test
 */

 package com.wnr.core

 import kotlin.test.assertEquals
 import kotlin.test.assertFalse
 import kotlin.test.assertNotNull
 import kotlin.test.assertNull
 import kotlin.test.assertTrue
 import org.junit.Test
 
 class JsonMapperTest {
 
     data class DummyUser(
         val id: Int,
         val name: String,
         val email: String? = null
     )
 
     data class Profile(
         val user: DummyUser,
         val isActive: Boolean = true
     )
 
     private val sampleJson = """
         {
             "id": 1,
             "name": "John Doe",
             "email": "john@example.com"
         }
     """.trimIndent()
 
     private val listJson = """
         [
             { "id": 1, "name": "User1", "email": "u1@mail.com" },
             { "id": 2, "name": "User2" }
         ]
     """.trimIndent()
 
     private val nestedJson = """
         {
             "user": {
                 "id": 10,
                 "name": "Nested User",
                 "email": "nested@mail.com"
             },
             "isActive": true
         }
     """.trimIndent()
 
     private val brokenJson = """{ name: 'No Quote }""" // rusak
 
     @Test fun `test valid JSON can be parsed to model`() {
         val result = JsonValidator.isValidModel<DummyUser>(sampleJson)
         assertTrue(result)
     }
 
     @Test fun `test roundtrip model to JSON to model`() {
         val original = JsonParser.fromJson<DummyUser>(sampleJson)
         val json = JsonParser.toJson(original)
         val parsedBack = JsonParser.fromJson<DummyUser>(json)
 
         assertEquals(original, parsedBack)
     }
 
     @Test fun `test invalid JSON triggers false`() {
         val isValid = JsonValidator.isValidModel<DummyUser>(brokenJson)
         assertFalse(isValid)
     }
 
     @Test fun `test missing optional field handled gracefully`() {
         val json = """{ "id": 99, "name": "NoEmailUser" }"""
         val model = JsonParser.fromJsonSafe<DummyUser>(json)
 
         assertNotNull(model)
         assertEquals("NoEmailUser", model?.name)
         assertNull(model?.email)
     }
 
     @Test fun `test convert map to model and back`() {
         val map = JsonParser.toMap(sampleJson)
         val model = JsonParser.fromMap<DummyUser>(map)
 
         assertEquals(1, model.id)
         assertEquals("John Doe", model.name)
     }
 
     @Test fun `test invalid model mapping throws or nulls`() {
         val json = """{ "id": "WRONG", "name": "Oops" }"""
         val model = JsonParser.fromJsonSafe<DummyUser>(json)
         assertNull(model)
     }
 
     @Test fun `test parsing list of model`() {
         val list = JsonParser.toList<DummyUser>(listJson)
         assertEquals(2, list.size)
         assertEquals("User2", list[1].name)
     }
 
     @Test fun `test nested object parsing`() {
         val profile = JsonParser.fromJson<Profile>(nestedJson)
         assertEquals("Nested User", profile.user.name)
         assertTrue(profile.isActive)
     }
 
     @Test fun `test JSON with empty string is still valid`() {
         val json = """{ "id": 5, "name": "", "email": null }"""
         val model = JsonParser.fromJsonSafe<DummyUser>(json)
         assertNotNull(model)
         assertEquals("", model?.name)
         assertNull(model?.email)
     }
 }
 