package no.novari.hmsreg.gateway

/** A valid HMSREG case as JSON, with one main document. */
internal fun validRequestBody(
    processed: String = "2026-06-03T10:13:15.0000000",
    documentBase64: String = "SG92ZWRkb2t1bWVudA==",
    deviationCodeFU: String = "Ikke relevant",
): String =
    """
    {
      "organizationName": "TEST ORGANISASJON AS",
      "instanceId": "aa9d0046-982c-4e7f-b112-c34c25c2076f",
      "organizationNumber": "123456789",
      "projectName": "Testprosjekt",
      "mainSupplier": "TEST LEVERANDØR AS",
      "processed": "$processed",
      "processedByEmail": "test@example.org",
      "status": "Godkjent",
      "type": "Innregistrering",
      "template": "Ikke relevant",
      "deviationCode": "Ikke relevant",
      "deviationCodeFU": "$deviationCodeFU",
      "projectId": "TEST-1",
      "department": "Testavdeling",
      "documents": [
        {
          "documentBase64": "$documentBase64",
          "documentDatetime": "2026-06-05 08:11",
          "filename": "test-dokument.pdf",
          "title": "Testdokument",
          "mediatype": "application/pdf",
          "isMainDocument": true
        }
      ]
    }
    """.trimIndent()
