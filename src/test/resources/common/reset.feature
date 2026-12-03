@ignore
Feature: Reset harness state (documents, downstream archive and injected faults)

  Scenario:
    Given url baseUrl
    And path 'admin', 'reset'
    When method post
    Then status 204
