/**
 * ₹0-Cost Google Apps Script Webhook for Music Wallah
 * Deploy: Extensions → Apps Script → Deploy → New Deployment → Web App (Execute as: Me, Access: Anyone)
 *
 * Tabs expected in your Google Sheet:
 *   1. "DAU" (columns: Timestamp | UUID | Event | AppVersion | AndroidAPI | TopGenre | TopTrack)
 *   2. "VIP" (columns: Timestamp | DeviceUUID | UTR | AmountINR | Verified)
 */
function doPost(e) {
  try {
    var body = JSON.parse(e.postData.contents || "{}");
    var ss = SpreadsheetApp.getActiveSpreadsheet();

    if (body.event === "daily_active") {
      var dauSheet = ss.getSheetByName("DAU") || ss.insertSheet("DAU");
      if (dauSheet.getLastRow() === 0) {
        dauSheet.appendRow(["Timestamp", "UUID", "Event", "AppVersion", "AndroidAPI", "TopGenre", "TopTrack"]);
      }
      dauSheet.appendRow([
        new Date().toISOString(),
        body.uuid || "",
        body.event || "",
        body.appVersion || "",
        body.androidApi || "",
        body.topGenre || "",
        body.topTrack || ""
      ]);
      return jsonResponse({ ok: true });
    }

    if (body.utr) {
      var vipSheet = ss.getSheetByName("VIP") || ss.insertSheet("VIP");
      if (vipSheet.getLastRow() === 0) {
        vipSheet.appendRow(["Timestamp", "DeviceUUID", "UTR", "AmountINR", "Verified"]);
      }
      var rows = vipSheet.getDataRange().getValues();
      var targetUtr = String(body.utr).trim();
      var verified = false;
      for (var i = 1; i < rows.length; i++) {
        if (String(rows[i][2]).trim() === targetUtr && String(rows[i][4]).toUpperCase() === "TRUE") {
          verified = true;
          break;
        }
      }
      if (!verified) {
        vipSheet.appendRow([new Date().toISOString(), body.deviceUuid || "", targetUtr, body.amountInr || 9, "PENDING"]);
      }
      return jsonResponse({ verified: verified });
    }

    return jsonResponse({ ok: false, error: "Unknown payload" });
  } catch (err) {
    return jsonResponse({ ok: false, error: String(err) });
  }
}

function jsonResponse(obj) {
  return ContentService.createTextOutput(JSON.stringify(obj))
    .setMimeType(ContentService.MimeType.JSON);
}
