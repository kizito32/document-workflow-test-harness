Feature: REST document lifecycle

  Background:
    * call read('classpath:common/reset.feature')
    * def Utils = Java.type('io.github.kizito32.harness.HarnessUtils')
    * def statusOf = function(entry) { return entry.status }

  Scenario: Submitting returns 202 Accepted straight away
    Given url baseUrl
    And path 'api', 'documents'
    And request { title: 'Receipt A', type: 'RECEIPT', content: 'Receipt for coffee beans' }
    When method post
    Then status 202
    And match response.id == '#uuid'
    And match response.history[0].status == 'RECEIVED'
    And match responseHeaders['Location'][0] == '/api/documents/' + response.id

  Scenario: A valid document moves through every step and is filed downstream
    * def content = 'Invoice 2026-001: 3 x consulting day, total R 15 000.00'
    * def result = call read('classpath:common/submit-and-wait.feature') { title: 'Invoice 2026-001', type: 'INVOICE', content: '#(content)' }
    * def doc = result.doc

    * match doc.status == 'ARCHIVED'
    * match doc.convertedFormat == 'PDF/A'
    * match doc.checksum == Utils.sha256(content)
    * match karate.map(doc.history, statusOf) == ['RECEIVED', 'VALIDATED', 'CONVERTED', 'ARCHIVED']
    * match doc.history[3].message == '#regex Filed as FIL-[0-9]{6}'

    # The document must have arrived downstream, intact
    Given url baseUrl
    And path 'downstream', 'archive', result.id
    When method get
    Then status 200
    And match response ==
      """
      {
        documentId: '#(result.id)',
        checksum: '#(Utils.sha256(content))',
        format: 'PDF/A',
        filingReference: '#regex FIL-[0-9]{6}',
        archivedAt: '#string'
      }
      """

  Scenario: The history endpoint agrees with the document record
    * def result = call read('classpath:common/submit-and-wait.feature') { title: 'Contract 7', type: 'CONTRACT', content: 'Service agreement, 12 months' }
    Given url baseUrl
    And path 'api', 'documents', result.id, 'history'
    When method get
    Then status 200
    And match response == result.doc.history
    And match each response contains { timestamp: '#string', message: '#string' }

  Scenario: A document that is too short is rejected and never filed
    * def result = call read('classpath:common/submit-and-wait.feature') { title: 'Tiny', type: 'RECEIPT', content: 'tiny' }
    * match result.doc.status == 'REJECTED'
    * match karate.map(result.doc.history, statusOf) == ['RECEIVED', 'REJECTED']

    Given url baseUrl
    And path 'downstream', 'archive', result.id
    When method get
    Then status 404

  Scenario: Documents are listed newest first
    * call read('classpath:common/submit-and-wait.feature') { title: 'First doc', type: 'INVOICE', content: 'The first document body' }
    * call read('classpath:common/submit-and-wait.feature') { title: 'Second doc', type: 'INVOICE', content: 'The second document body' }
    Given url baseUrl
    And path 'api', 'documents'
    When method get
    Then status 200
    And match response[*].title == ['Second doc', 'First doc']

  Scenario: Unknown document ids return 404
    Given url baseUrl
    And path 'api', 'documents', 'does-not-exist'
    When method get
    Then status 404
    And match response.error == 'No document with id does-not-exist'
