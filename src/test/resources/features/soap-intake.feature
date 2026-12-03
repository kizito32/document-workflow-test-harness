Feature: SOAP intake

  Background:
    * call read('classpath:common/reset.feature')
    * configure retry = { count: 40, interval: 200 }
    * def envelope = function(inner) { return '<soapenv:Envelope xmlns:soapenv="http://schemas.xmlsoap.org/soap/envelope/"><soapenv:Body>' + inner + '</soapenv:Body></soapenv:Envelope>' }
    * def Utils = Java.type('io.github.kizito32.harness.HarnessUtils')

  Scenario: A document submitted over SOAP is processed and filed downstream
    * def content = 'Invoice 42 submitted over SOAP, total R 1 200.00'
    Given url baseUrl + '/soap/documents'
    And header Content-Type = 'text/xml; charset=utf-8'
    And header SOAPAction = 'SubmitDocument'
    And request envelope('<SubmitDocumentRequest><title>SOAP Invoice 42</title><type>invoice</type><content>' + content + '</content></SubmitDocumentRequest>')
    When method post
    Then status 200
    * def id = karate.xmlPath(response, '//documentId')
    * match id == '#uuid'

    # Track it through the pipeline using the SOAP status operation
    Given url baseUrl + '/soap/documents'
    And header Content-Type = 'text/xml; charset=utf-8'
    And request envelope('<GetDocumentStatusRequest><documentId>' + id + '</documentId></GetDocumentStatusRequest>')
    And retry until karate.xmlPath(response, '//status') == 'ARCHIVED'
    When method post
    Then status 200

    # Confirm the data arrived downstream unchanged
    Given url baseUrl
    And path 'downstream', 'archive', id
    When method get
    Then status 200
    And match response.checksum == Utils.sha256(content)
    And match response.filingReference == '#regex FIL-[0-9]{6}'

  Scenario: A document submitted over SOAP is visible through REST
    Given url baseUrl + '/soap/documents'
    And header Content-Type = 'text/xml'
    And request envelope('<SubmitDocumentRequest><title>Cross-channel</title><type>RECEIPT</type><content>Submitted via SOAP, read via REST</content></SubmitDocumentRequest>')
    When method post
    Then status 200
    * def id = karate.xmlPath(response, '//documentId')

    Given url baseUrl
    And path 'api', 'documents', id
    When method get
    Then status 200
    And match response.title == 'Cross-channel'
    And match response.type == 'RECEIPT'

  Scenario Outline: SOAP faults are returned for bad requests - <name>
    Given url baseUrl + '/soap/documents'
    And header Content-Type = 'text/xml'
    And request envelope(inner)
    When method post
    Then status 500
    And match karate.xmlPath(response, '//faultcode') == 'soapenv:Client'
    And match karate.xmlPath(response, '//faultstring') contains expected

    Examples:
      | name           | inner                                                                                                           | expected                    |
      | unknown type   | '<SubmitDocumentRequest><title>T</title><type>LETTER</type><content>long enough content</content></SubmitDocumentRequest>' | 'Unknown document type'     |
      | blank title    | '<SubmitDocumentRequest><title> </title><type>INVOICE</type><content>long enough content</content></SubmitDocumentRequest>' | 'title must not be blank'   |
      | unknown op     | '<DeleteEverythingRequest/>'                                                                                    | 'Unknown operation'         |
      | unknown doc id | '<GetDocumentStatusRequest><documentId>nope</documentId></GetDocumentStatusRequest>'                            | 'No document with id nope'  |

  Scenario: Malformed XML returns a SOAP fault
    Given url baseUrl + '/soap/documents'
    And header Content-Type = 'text/xml'
    And request '<soapenv:Envelope><not-closed>'
    When method post
    Then status 500
    And match karate.xmlPath(response, '//faultstring') == 'Malformed XML'
