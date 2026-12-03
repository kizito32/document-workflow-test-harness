Feature: REST input validation

  Background:
    * call read('classpath:common/reset.feature')
    * def payloads =
      """
      {
        blankTitle:   { title: ' ', type: 'INVOICE', content: 'long enough content' },
        missingTitle: { type: 'INVOICE', content: 'long enough content' },
        missingType:  { title: 'Doc', content: 'long enough content' },
        blankContent: { title: 'Doc', type: 'INVOICE', content: '' },
        unknownType:  { title: 'Doc', type: 'LETTER', content: 'long enough content' }
      }
      """

  Scenario Outline: Invalid submissions get a 400 with a clear message - <name>
    Given url baseUrl
    And path 'api', 'documents'
    And request payloads[key]
    When method post
    Then status 400
    And match response.errors[*].message contains expected

    Examples:
      | name          | key          | expected                                          |
      | blank title   | blankTitle   | title must not be blank                           |
      | missing title | missingTitle | title must not be blank                           |
      | missing type  | missingType  | type is required (INVOICE, CONTRACT or RECEIPT)   |
      | blank content | blankContent | content must not be blank                         |
      | unknown type  | unknownType  | Malformed JSON or an invalid value (check type)   |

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
