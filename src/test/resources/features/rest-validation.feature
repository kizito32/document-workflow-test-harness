Feature: REST input validation

  Background:
    * call read('classpath:common/reset.feature')

  Scenario Outline: Invalid submissions get a 400 with a clear message - <name>
    Given url baseUrl
    And path 'api', 'documents'
    And request payload
    When method post
    Then status 400
    And match response.errors[*].message contains expected

    Examples:
      | name             | payload                                                           | expected                                                    |
      | blank title      | { title: ' ', type: 'INVOICE', content: 'long enough content' }   | 'title must not be blank'                                   |
      | missing title    | { type: 'INVOICE', content: 'long enough content' }               | 'title must not be blank'                                   |
      | missing type     | { title: 'Doc', content: 'long enough content' }                  | 'type is required (INVOICE, CONTRACT or RECEIPT)'           |
      | blank content    | { title: 'Doc', type: 'INVOICE', content: '' }                    | 'content must not be blank'                                 |
      | unknown type     | { title: 'Doc', type: 'LETTER', content: 'long enough content' }  | 'Malformed JSON or an invalid value (check type)'           |

  Scenario: A title over 120 characters is rejected
    * def repeatChar = function(c, n) { var s = ''; for (var i = 0; i < n; i++) s += c; return s }
    Given url baseUrl
    And path 'api', 'documents'
    And request { title: '#(repeatChar("a", 121))', type: 'INVOICE', content: 'long enough content' }
    When method post
    Then status 400
    And match response.errors[*].message contains 'title must be at most 120 characters'

  Scenario: Nothing is stored when validation fails
    Given url baseUrl
    And path 'api', 'documents'
    And request { title: '', type: 'INVOICE', content: 'long enough content' }
    When method post
    Then status 400

    Given url baseUrl
    And path 'api', 'documents'
    When method get
    Then status 200
    And match response == []
