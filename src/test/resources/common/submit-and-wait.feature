@ignore
Feature: Submit a document over REST and wait until it reaches a terminal status

  # Arguments: title, type, content. Returns: id, doc (the final document record)
  Scenario:
    * configure retry = { count: 40, interval: 200 }
    Given url baseUrl
    And path 'api', 'documents'
    And request { title: '#(title)', type: '#(type)', content: '#(content)' }
    When method post
    Then status 202
    * def id = response.id

    Given url baseUrl
    And path 'api', 'documents', id
    And retry until response.status == 'ARCHIVED' || response.status == 'FAILED' || response.status == 'REJECTED'
    When method get
    Then status 200
    * def doc = response
