package io.github.kizito32.harness.web;

import io.github.kizito32.harness.model.DocumentRecord;
import io.github.kizito32.harness.model.DocumentType;
import io.github.kizito32.harness.model.SubmitRequest;
import io.github.kizito32.harness.service.DocumentRepository;
import io.github.kizito32.harness.service.PipelineService;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import java.io.IOException;
import java.io.StringReader;
import java.util.Set;
import java.util.TreeSet;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;

/**
 * A deliberately small SOAP 1.1 endpoint (envelopes over HTTP, no WSDL) offering the same intake
 * as the REST API: SubmitDocumentRequest and GetDocumentStatusRequest. Errors come back as SOAP faults.
 */
@RestController
@RequestMapping("/soap")
public class SoapController {

    private static final String SOAP_ENVELOPE_NS = "http://schemas.xmlsoap.org/soap/envelope/";

    private final PipelineService pipeline;
    private final DocumentRepository repository;
    private final Validator validator;

    public SoapController(PipelineService pipeline, DocumentRepository repository, Validator validator) {
        this.pipeline = pipeline;
        this.repository = repository;
        this.validator = validator;
    }

    @PostMapping(path = "/documents", consumes = {MediaType.TEXT_XML_VALUE, MediaType.APPLICATION_XML_VALUE})
    public ResponseEntity<String> handle(@RequestBody String envelope) {
        try {
            Element operation = firstBodyChild(parse(envelope));
            String body = switch (operation.getLocalName()) {
                case "SubmitDocumentRequest" -> submit(operation);
                case "GetDocumentStatusRequest" -> status(operation);
                default -> throw new SoapFault("Client", "Unknown operation: " + operation.getLocalName());
            };
            return ResponseEntity.ok().contentType(MediaType.TEXT_XML).body(envelope(body));
        } catch (SoapFault fault) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .contentType(MediaType.TEXT_XML)
                    .body(envelope("<soapenv:Fault><faultcode>soapenv:" + fault.code + "</faultcode>"
                            + "<faultstring>" + escape(fault.getMessage()) + "</faultstring></soapenv:Fault>"));
        }
    }

    private String submit(Element operation) {
        String typeText = text(operation, "type");
        DocumentType type = null;
        if (typeText != null && !typeText.isBlank()) {
            try {
                type = DocumentType.valueOf(typeText.trim().toUpperCase());
            } catch (IllegalArgumentException e) {
                throw new SoapFault("Client", "Unknown document type: " + typeText);
            }
        }
        SubmitRequest request = new SubmitRequest(text(operation, "title"), type, text(operation, "content"));

        Set<String> problems = new TreeSet<>();
        for (ConstraintViolation<SubmitRequest> violation : validator.validate(request)) {
            problems.add(violation.getMessage());
        }
        if (!problems.isEmpty()) {
            throw new SoapFault("Client", "Validation failed: " + String.join("; ", problems));
        }

        DocumentRecord record = pipeline.submit(request);
        return "<SubmitDocumentResponse><documentId>" + record.getId() + "</documentId>"
                + "<status>" + record.getStatus() + "</status></SubmitDocumentResponse>";
    }

    private String status(Element operation) {
        String id = text(operation, "documentId");
        DocumentRecord record = id == null ? null : repository.find(id.trim()).orElse(null);
        if (record == null) {
            throw new SoapFault("Client", "No document with id " + id);
        }
        return "<GetDocumentStatusResponse><documentId>" + record.getId() + "</documentId>"
                + "<status>" + record.getStatus() + "</status></GetDocumentStatusResponse>";
    }

    private static Document parse(String xml) {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            factory.setXIncludeAware(false);
            factory.setExpandEntityReferences(false);
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            return factory.newDocumentBuilder().parse(new InputSource(new StringReader(xml)));
        } catch (SAXException | IOException e) {
            throw new SoapFault("Client", "Malformed XML");
        } catch (ParserConfigurationException e) {
            throw new SoapFault("Server", "XML parser is not available");
        }
    }

    private static Element firstBodyChild(Document document) {
        Element root = document.getDocumentElement();
        if (!"Envelope".equals(root.getLocalName()) || !SOAP_ENVELOPE_NS.equals(root.getNamespaceURI())) {
            throw new SoapFault("Client", "Expected a SOAP 1.1 Envelope");
        }
        Element body = firstChildElement(root, "Body");
        Element operation = body == null ? null : firstChildElement(body, null);
        if (operation == null) {
            throw new SoapFault("Client", "SOAP Body is empty");
        }
        return operation;
    }

    private static Element firstChildElement(Element parent, String localName) {
        for (Node child = parent.getFirstChild(); child != null; child = child.getNextSibling()) {
            if (child instanceof Element element && (localName == null || localName.equals(element.getLocalName()))) {
                return element;
            }
        }
        return null;
    }

    private static String text(Element parent, String localName) {
        NodeList nodes = parent.getElementsByTagNameNS("*", localName);
        return nodes.getLength() == 0 ? null : nodes.item(0).getTextContent();
    }

    private static String envelope(String body) {
        return "<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
                + "<soapenv:Envelope xmlns:soapenv=\"" + SOAP_ENVELOPE_NS + "\">"
                + "<soapenv:Body>" + body + "</soapenv:Body></soapenv:Envelope>";
    }

    private static String escape(String value) {
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&apos;");
    }

    private static final class SoapFault extends RuntimeException {
        private final String code;

        private SoapFault(String code, String message) {
            super(message);
            this.code = code;
        }
    }
}
