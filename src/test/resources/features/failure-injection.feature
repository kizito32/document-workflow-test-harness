Feature: Failure injection - failures are tracked and nothing reaches downstream

  Background:
    * call read('classpath:common/reset.feature')
    * def statusOf = function(entry) { return entry.status }

  Scenario Outline: A failure at <faultStep> fails the document and keeps it out of the archive
    Given url baseUrl
    And path 'admin', 'faults', faultStep
    When method post
    Then status 200
    And match response == '#[1]'
    And match response[0] == faultStep

    * def result = call read('classpath:common/submit-and-wait.feature') { title: 'Doomed doc', type: 'CONTRACT', content: 'A contract that cannot be filed' }
    * match result.doc.status == 'FAILED'
    * def last = result.doc.history[result.doc.history.length - 1]
    * match last.message == 'Fault injected at step ' + faultStep

    Given url baseUrl
    And path 'downstream', 'archive', result.id
    When method get
    Then status 404

    Examples:
      | faultStep |
      | VALIDATE  |
      | CONVERT   |
      | ARCHIVE   |

  Scenario: A failure at ARCHIVE keeps the history of the steps that did succeed
    Given url baseUrl
    And path 'admin', 'faults', 'ARCHIVE'
    When method post
    Then status 200

    * def result = call read('classpath:common/submit-and-wait.feature') { title: 'Almost filed', type: 'INVOICE', content: 'Invoice that fails at the last step' }
    * match karate.map(result.doc.history, statusOf) == ['RECEIVED', 'VALIDATED', 'CONVERTED', 'FAILED']
    * match result.doc.convertedFormat == 'PDF/A'

  Scenario: The pipeline recovers once the fault is cleared
    Given url baseUrl
    And path 'admin', 'faults', 'ARCHIVE'
    When method post
    Then status 200
    * def failed = call read('classpath:common/submit-and-wait.feature') { title: 'Before recovery', type: 'INVOICE', content: 'Submitted while archive is down' }
    * match failed.doc.status == 'FAILED'

    Given url baseUrl
    And path 'admin', 'faults'
    When method delete
    Then status 204

    Given url baseUrl
    And path 'admin', 'faults'
    When method get
    Then status 200
    And match response == []

    * def recovered = call read('classpath:common/submit-and-wait.feature') { title: 'After recovery', type: 'INVOICE', content: 'Submitted once archive is back' }
    * match recovered.doc.status == 'ARCHIVED'

  Scenario: A single fault can be cleared while others stay active
    Given url baseUrl
    And path 'admin', 'faults', 'CONVERT'
    When method post
    Then status 200
    Given url baseUrl
    And path 'admin', 'faults', 'ARCHIVE'
    When method post
    Then status 200

    Given url baseUrl
    And path 'admin', 'faults', 'ARCHIVE'
    When method delete
    Then status 200
    And match response == '#[1]'
    And match response[0] == 'CONVERT'

  Scenario: An unknown fault step is rejected
    Given url baseUrl
    And path 'admin', 'faults', 'TELEPORT'
    When method post
    Then status 400
    And match response.errors[0].field == 'step'
