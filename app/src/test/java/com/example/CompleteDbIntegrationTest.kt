package com.example

import com.example.data.*
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import org.junit.Assert.*
import org.junit.Test

class CompleteDbIntegrationTest {

  private val moshi: Moshi = Moshi.Builder()
    .add(KotlinJsonAdapterFactory())
    .build()

  @Test
  fun destinationDto_deserializesCompleteDbFields() {
    val json = """
      {
        "id": "dest_sahyadri_reserve",
        "slug": "sahyadri-valley-reserve",
        "name": "Sahyadri Valley Reserve",
        "state": "Maharashtra",
        "country": "India",
        "latitude": 18.5204,
        "longitude": 73.6567,
        "highlights": ["Valley Sunrise Ridge", "Eco Nature Walk"],
        "categories": ["Nature", "Eco-Retreat"],
        "tags": ["example", "mountains"],
        "cover_image_url": "",
        "status": "PUBLISHED",
        "is_published": true
      }
    """.trimIndent()
    val dto = moshi.adapter(BackendDestinationDto::class.java).fromJson(json)
    assertNotNull(dto)
    assertEquals("dest_sahyadri_reserve", dto!!.id)
    assertEquals(18.5204, dto.latitude!!, 0.0001)
    assertEquals(2, dto.highlights.size)
    assertEquals("PUBLISHED", dto.status)
    assertTrue(dto.is_published)
  }

  @Test
  fun itineraryDto_deserializesDayWiseStructure() {
    val json = """
      {
        "status": "SUCCESS",
        "total": 1,
        "itineraries": [
          {
            "id": "itin_01",
            "title": "Sahyadri 2-Day Immersion",
            "destination_id": "dest_sahyadri_reserve",
            "destination_name": "Sahyadri Valley Reserve",
            "duration_days": 2,
            "status": "PUBLISHED",
            "days": [
              {
                "day_number": 1,
                "title": "Arrival & Ridge Walk",
                "activities": ["Sunrise Trek"],
                "attractions": ["Valley Viewpoint"],
                "timings": "06:30-18:00",
                "meals": "Breakfast, Dinner"
              }
            ]
          }
        ]
      }
    """.trimIndent()
    val resp = moshi.adapter(BackendItinerariesListResponse::class.java).fromJson(json)
    assertNotNull(resp)
    assertEquals(1, resp!!.total)
    assertEquals(1, resp.itineraries.first().days.size)
    assertEquals("Arrival & Ridge Walk", resp.itineraries.first().days.first().title)
  }

  @Test
  fun busSchedulesListResponse_parsesBackendBusesKey() {
    val json = """
      {
        "status": "success",
        "total_results": 1,
        "buses": [
          {
            "id": "sch_001",
            "operator_id": "op_beta",
            "operator_name": "Beta Express",
            "origin": "Pune",
            "destination": "Nashik",
            "bus_type": "AC Seater",
            "price_inr": 650,
            "available_seats": 18,
            "is_active": true
          }
        ]
      }
    """.trimIndent()
    val resp = moshi.adapter(BackendBusSchedulesListResponse::class.java).fromJson(json)
    assertNotNull(resp)
    assertEquals(1, resp!!.buses.size)
    assertEquals("Beta Express", resp.buses.first().operator_name)
    assertEquals(650.0, resp.buses.first().price_inr, 0.01)
  }

  @Test
  fun brandingAndExcelAndKnowledgeDtos_deserializeCleanly() {
    val brandJson = """
      {"status":"SUCCESS","branding":{"app_name":"RoamingIQ","tagline":"Travel Smarter.","primary_color_hex":"#F28C28","branding_version":3}}
    """.trimIndent()
    val brandResp = moshi.adapter(BackendBrandingResponse::class.java).fromJson(brandJson)
    assertEquals("RoamingIQ", brandResp?.branding?.app_name)
    assertEquals(3, brandResp?.branding?.branding_version)

    val kbJson = """
      {"id":"kb_1","title":"Permit Guide","content":"Rule text","category":"PERMITS","file_format":"pdf","version":2,"processing_status":"PROCESSED","is_enabled":true,"chunk_size":400,"chunk_count":3}
    """.trimIndent()
    val kbDto = moshi.adapter(BackendKnowledgeDocumentDto::class.java).fromJson(kbJson)
    assertEquals("PERMITS", kbDto?.category)
    assertEquals("pdf", kbDto?.file_format)
    assertEquals(2, kbDto?.version)
    assertTrue(kbDto?.is_enabled == true)

    val histJson = """
      {"status":"SUCCESS","jobs":[{"id":"imp_1","module":"destinations","filename":"dests.xlsx","status":"COMPLETED","total_rows":5,"inserted_rows":4,"skipped_rows":1,"failed_rows":0}]}
    """.trimIndent()
    val histResp = moshi.adapter(BackendExcelHistoryResponse::class.java).fromJson(histJson)
    assertEquals(1, histResp?.jobs?.size)
    assertEquals(4, histResp?.jobs?.first()?.inserted_rows)
  }

  @Test
  fun defaultProductionBackendUrl_preservedAndSecure() {
    assertEquals(
      "https://roamingiq-backend-824410808428.asia-south1.run.app",
      BackendClient.DEFAULT_PRODUCTION_URL
    )
    assertFalse(BackendClient.DEFAULT_PRODUCTION_URL.contains("AIza"))
  }
}
