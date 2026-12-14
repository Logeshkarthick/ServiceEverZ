package com.relevantz.ticketservice.workflow;

import java.io.InputStream;
import java.util.Set;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import com.relevantz.ticketservice.model.TicketStatus;

/**
 * Parses a BPMN 2.0 XML file (as authored by any standard BPMN2 modeler)
 * into a {@link BpmnProcessDefinition} graph, using nothing beyond the JDK's
 * built-in {@code javax.xml.parsers} DOM parser.
 *
 * This intentionally does NOT depend on jBPM's own {@code jbpm-bpmn2}
 * parser module (or any other new library) — see the comment block at the
 * top of {@code ticket-lifecycle.bpmn2} for why: jBPM 7.x's transitive
 * Drools/KIE core is a different, binary-incompatible major line from the
 * Drools 9.44.0.Final already used for SLA/approval rules in this service,
 * and this service must not touch that existing Drools setup.
 *
 * Only the constructs actually used by ticket-lifecycle.bpmn2 are parsed:
 * {@code startEvent}, {@code endEvent}, {@code userTask}/{@code task}, and
 * {@code sequenceFlow} (with an optional {@code relevantz:guard} attribute
 * carrying the name of a guard condition).
 */
public final class BpmnProcessLoader {

    private static final String BPMN_NS = "http://www.omg.org/spec/BPMN/20100524/MODEL";
    private static final String RELEVANTZ_NS = "http://relevantz.com/serviceeverz/ticket-workflow";

    private static final Set<String> NODE_LOCAL_NAMES =
            Set.of("startEvent", "endEvent", "userTask", "task", "serviceTask", "scriptTask");

    private BpmnProcessLoader() {
    }

    public static BpmnProcessDefinition load(InputStream bpmnXml) {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            // Harden against XXE — this file only ever ships from our own classpath,
            // but there is no reason to allow external entity resolution at all.
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setXIncludeAware(false);
            factory.setExpandEntityReferences(false);

            DocumentBuilder builder = factory.newDocumentBuilder();
            Document doc = builder.parse(bpmnXml);
            doc.getDocumentElement().normalize();

            Element processEl = firstElementByLocalName(doc.getDocumentElement(), "process");
            if (processEl == null) {
                throw new IllegalStateException("ticket-lifecycle.bpmn2 has no <bpmn2:process> element");
            }

            String processId = processEl.getAttribute("id");
            String processName = processEl.hasAttribute("name") ? processEl.getAttribute("name") : processId;

            BpmnProcessDefinition definition = new BpmnProcessDefinition(processId, processName);

            NodeList children = processEl.getChildNodes();
            for (int i = 0; i < children.getLength(); i++) {
                Node n = children.item(i);
                if (n.getNodeType() != Node.ELEMENT_NODE || !BPMN_NS.equals(n.getNamespaceURI())) {
                    continue;
                }
                Element el = (Element) n;
                String local = el.getLocalName();

                if (NODE_LOCAL_NAMES.contains(local)) {
                    definition.addNode(toNode(el, local));
                } else if ("sequenceFlow".equals(local)) {
                    definition.addTransition(toTransition(el));
                }
            }

            if (definition.nodeCount() == 0 || definition.transitionCount() == 0) {
                throw new IllegalStateException(
                        "ticket-lifecycle.bpmn2 parsed with no nodes/transitions — check the file is well-formed");
            }

            return definition;
        } catch (Exception e) {
            throw new IllegalStateException("Failed to load ticket-lifecycle.bpmn2 workflow definition: "
                    + e.getMessage(), e);
        }
    }

    private static WorkflowNode toNode(Element el, String bpmnType) {
        String id = el.getAttribute("id");
        String name = el.hasAttribute("name") ? el.getAttribute("name") : id;
        String statusAttr = el.getAttributeNS(RELEVANTZ_NS, "status");
        TicketStatus status = null;
        if (statusAttr != null && !statusAttr.isBlank()) {
            try {
                status = TicketStatus.valueOf(statusAttr.trim());
            } catch (IllegalArgumentException ex) {
                throw new IllegalStateException("Unknown TicketStatus '" + statusAttr
                        + "' on BPMN node id=" + id + " — check relevantz:status in ticket-lifecycle.bpmn2");
            }
        }
        return new WorkflowNode(id, name, bpmnType, status);
    }

    private static WorkflowTransition toTransition(Element el) {
        String id = el.getAttribute("id");
        String name = el.hasAttribute("name") ? el.getAttribute("name") : null;
        String source = el.getAttribute("sourceRef");
        String target = el.getAttribute("targetRef");

        String guardName = null;
        Element conditionEl = firstElementByLocalName(el, "conditionExpression");
        if (conditionEl != null) {
            String guardAttr = conditionEl.getAttributeNS(RELEVANTZ_NS, "guard");
            if (guardAttr != null && !guardAttr.isBlank()) {
                guardName = guardAttr.trim();
            }
        }

        return new WorkflowTransition(id, name, source, target, guardName);
    }

    private static Element firstElementByLocalName(Element parent, String localName) {
        NodeList children = parent.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            Node n = children.item(i);
            if (n.getNodeType() == Node.ELEMENT_NODE && localName.equals(n.getLocalName())) {
                return (Element) n;
            }
        }
        return null;
    }
}
