package eu.artofcoding.erechnung.application.http;

import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.List;

/**
 * The tools for the assistant and {@code /mcp} of OrgMe: the body of {@code GET /tools} (rule 17 of
 * ADR-0001 of rbe/orgme-contract, docs/adr/ADR-2026-12-30-7fx.md). The input of a tool is what
 * {@code shared/openapi.json} says about its route. No tool reaches a host outside the machine.
 */
final class AssistantTools {

  private record Tool(String name, String kind, String method, String path, String description) {}

  private static final List<Tool> TOOLS =
      List.of(
          new Tool(
              "list_invoices",
              "read",
              "GET",
              "/invoices",
              "Lists the outgoing invoices of the owner, newest number first. sent false is a draft."
                  + " When next is there, there are more: ask again with it as offset."),
          new Tool(
              "read_invoice",
              "read",
              "GET",
              "/invoices/{number}",
              "Reads one outgoing invoice with its dates, seller, buyer, lines, and totals."),
          new Tool(
              "delete_draft",
              "delete",
              "DELETE",
              "/invoices/{number}",
              "Deletes an invoice that was not sent. Only the last number of a range is given again;"
                  + " an earlier one stays a gap, so say that before you delete it."),
          new Tool(
              "list_pdfs",
              "read",
              "GET",
              "/pdfs",
              "Lists the other PDF files of E-Rechnung, such as invoices of suppliers to check."
                  + " When next is there, there are more: ask again with it as offset."),
          new Tool(
              "check_pdf",
              "read",
              "POST",
              "/invoices/check",
              "Checks whether a PDF of list_pdfs or read_invoice is a valid ZUGFeRD invoice (PDF/A-3 and"
                  + " EN 16931). Answers valid and a report."));

  private AssistantTools() {
    throw new AssertionError();
  }

  static ObjectNode list(OpenApiValidator contract) {
    var body = Replies.MAPPER.createObjectNode();
    var tools = body.putArray("tools");
    for (var tool : TOOLS) {
      tools
          .addObject()
          .put("name", tool.name())
          .put("description", tool.description())
          .put("method", tool.method())
          .put("path", tool.path())
          .put("kind", tool.kind())
          .put("external", false)
          .set("input", contract.argumentSchema(tool.path(), tool.method()));
    }
    return body;
  }
}
