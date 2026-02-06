// ─────────────────────────────────────────────────────────────────────────────
// NlOverheid.Wcag.Explorer — NiFi WCAG Checker HTTP Client
//
// Communiceert met de Apache NiFi backend via de ListenHTTP endpoint.
// Stuurt .docx bestanden als multipart/form-data en ontvangt een JSON-rapport.
//
// De source.application header wordt op "windows-explorer" gezet, zodat NiFi
// het bestand routeert naar WcagAccessibilityCheck (JSON-rapport terug).
// ─────────────────────────────────────────────────────────────────────────────

using System.Net.Http.Headers;
using System.Text.Json;
using System.Text.Json.Serialization;

namespace NlOverheid.Wcag.Explorer.NifiClient;

// ─── Rapport-model (identiek aan NiFi AccessibilityReport JSON) ─────────────

/// <summary>
/// Volledig WCAG-rapport zoals geretourneerd door de NiFi backend.
/// Komt overeen met nl.overheid.wcag.model.AccessibilityReport (Java).
/// </summary>
public sealed class WcagReport
{
    [JsonPropertyName("documentId")]
    public string? DocumentId { get; set; }

    [JsonPropertyName("sourceApplication")]
    public string? SourceApplication { get; set; }

    [JsonPropertyName("callbackUrl")]
    public string? CallbackUrl { get; set; }

    [JsonPropertyName("timestamp")]
    public string? Timestamp { get; set; }

    [JsonPropertyName("summary")]
    public WcagSummary? Summary { get; set; }

    [JsonPropertyName("findings")]
    public List<WcagFinding> Findings { get; set; } = [];
}

public sealed class WcagSummary
{
    [JsonPropertyName("errors")]
    public int Errors { get; set; }

    [JsonPropertyName("warnings")]
    public int Warnings { get; set; }

    [JsonPropertyName("infos")]
    public int Infos { get; set; }

    [JsonPropertyName("totalFindings")]
    public int TotalFindings { get; set; }

    [JsonPropertyName("wcagCriteriaAffected")]
    public int WcagCriteriaAffected { get; set; }

    [JsonPropertyName("findingsPerCheck")]
    public Dictionary<string, int> FindingsPerCheck { get; set; } = [];
}

public sealed class WcagFinding
{
    [JsonPropertyName("checkId")]
    public string CheckId { get; set; } = "";

    [JsonPropertyName("severity")]
    [JsonConverter(typeof(JsonStringEnumConverter))]
    public Severity Severity { get; set; }

    [JsonPropertyName("wcagCriterion")]
    public string WcagCriterion { get; set; } = "";

    [JsonPropertyName("wcagLevel")]
    public string WcagLevel { get; set; } = "";

    [JsonPropertyName("message")]
    public string Message { get; set; } = "";

    [JsonPropertyName("suggestion")]
    public string Suggestion { get; set; } = "";

    [JsonPropertyName("location")]
    public WcagFindingLocation? Location { get; set; }

    /// <summary>
    /// Severity-icoon voor weergave in de UI.
    /// </summary>
    public string SeverityIcon => Severity switch
    {
        Severity.ERROR   => "❌",
        Severity.WARNING => "⚠️",
        Severity.INFO    => "ℹ️",
        _                => "•"
    };
}

public sealed class WcagFindingLocation
{
    [JsonPropertyName("type")]
    public string Type { get; set; } = "";

    [JsonPropertyName("bodyElementIndex")]
    public int BodyElementIndex { get; set; }

    [JsonPropertyName("paragraphIndex")]
    public int? ParagraphIndex { get; set; }

    [JsonPropertyName("imageId")]
    public string? ImageId { get; set; }

    [JsonPropertyName("imageName")]
    public string? ImageName { get; set; }

    [JsonPropertyName("tableIndex")]
    public int? TableIndex { get; set; }

    [JsonPropertyName("rowIndex")]
    public int? RowIndex { get; set; }

    [JsonPropertyName("cellIndex")]
    public int? CellIndex { get; set; }

    [JsonPropertyName("textSnippet")]
    public string? TextSnippet { get; set; }
}

public enum Severity
{
    ERROR,
    WARNING,
    INFO
}

/// <summary>
/// Status op basis van het rapport: FAIL bij fouten, REVIEW bij
/// waarschuwingen, anders PASS.
/// </summary>
public enum WcagStatus
{
    PASS,
    REVIEW,
    FAIL
}

/// <summary>
/// Resultaat van een WCAG-controle: het rapport plus afgeleide status.
/// </summary>
public sealed class CheckResult
{
    public required WcagReport Report { get; init; }
    public required WcagStatus Status { get; init; }
}

// ─── Configuratie ────────────────────────────────────────────────────────────

/// <summary>
/// Instellingen voor de NiFi-verbinding.
/// Wordt opgeslagen in %LOCALAPPDATA%\WcagExplorer\settings.json
/// </summary>
public sealed class NifiSettings
{
    private static readonly string SettingsDir =
        Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData),
                      "WcagExplorer");

    private static readonly string SettingsFile =
        Path.Combine(SettingsDir, "settings.json");

    [JsonPropertyName("endpoint")]
    public string Endpoint { get; set; } = "https://localhost:8443/wcag/check";

    [JsonPropertyName("timeout")]
    public int TimeoutSeconds { get; set; } = 60;

    /// <summary>
    /// Laadt instellingen uit het bestand, of retourneert defaults.
    /// </summary>
    public static NifiSettings Load()
    {
        try
        {
            if (File.Exists(SettingsFile))
            {
                var json = File.ReadAllText(SettingsFile);
                return JsonSerializer.Deserialize<NifiSettings>(json) ?? new NifiSettings();
            }
        }
        catch
        {
            // Bij fouten: gebruik defaults
        }
        return new NifiSettings();
    }

    /// <summary>
    /// Slaat instellingen op naar het bestand.
    /// </summary>
    public void Save()
    {
        try
        {
            Directory.CreateDirectory(SettingsDir);
            var json = JsonSerializer.Serialize(this, new JsonSerializerOptions
            {
                WriteIndented = true
            });
            File.WriteAllText(SettingsFile, json);
        }
        catch
        {
            // Stille fout — niet kritiek
        }
    }
}

// ─── HTTP Client ─────────────────────────────────────────────────────────────

/// <summary>
/// HTTP client voor communicatie met de NiFi WCAG Checker backend.
/// Thread-safe: gebruikt een gedeelde HttpClient.
/// </summary>
public sealed class WcagCheckerClient : IDisposable
{
    private readonly HttpClient _http;
    private readonly NifiSettings _settings;

    private static readonly JsonSerializerOptions JsonOptions = new()
    {
        PropertyNameCaseInsensitive = true,
        Converters = { new JsonStringEnumConverter() }
    };

    public WcagCheckerClient(NifiSettings? settings = null)
    {
        _settings = settings ?? NifiSettings.Load();

        var handler = new HttpClientHandler
        {
            // Overheidscertificaten: trust self-signed voor interne NiFi
            ServerCertificateCustomValidationCallback = (_, _, _, _) => true
        };

        _http = new HttpClient(handler)
        {
            Timeout = TimeSpan.FromSeconds(_settings.TimeoutSeconds)
        };
    }

    /// <summary>
    /// Controleert een .docx bestand op WCAG-toegankelijkheid.
    /// </summary>
    /// <param name="filePath">Volledig pad naar het .docx bestand</param>
    /// <param name="progress">Optionele voortgangsmelding</param>
    /// <returns>CheckResult met rapport en status</returns>
    public async Task<CheckResult> CheckDocumentAsync(
        string filePath,
        IProgress<string>? progress = null)
    {
        var fileName = Path.GetFileName(filePath);
        progress?.Report($"Bezig met verzenden van '{fileName}'...");

        // Bestand als multipart/form-data
        using var fileStream = File.OpenRead(filePath);
        using var content = new MultipartFormDataContent();
        var fileContent = new StreamContent(fileStream);
        fileContent.Headers.ContentType = new MediaTypeHeaderValue(
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document");
        content.Add(fileContent, "file", fileName);

        // Headers voor NiFi routing
        using var request = new HttpRequestMessage(HttpMethod.Post, _settings.Endpoint)
        {
            Content = content
        };
        request.Headers.Add("source.application", "windows-explorer");
        request.Headers.Add("source.document.id", fileName);

        progress?.Report("Wachten op NiFi-rapport...");

        var response = await _http.SendAsync(request);

        if (!response.IsSuccessStatusCode)
        {
            var errorBody = await response.Content.ReadAsStringAsync();
            throw new WcagCheckerException(
                $"NiFi gaf statuscode {(int)response.StatusCode}: {errorBody}",
                (int)response.StatusCode);
        }

        progress?.Report("Rapport verwerken...");

        var json = await response.Content.ReadAsStringAsync();
        var report = JsonSerializer.Deserialize<WcagReport>(json, JsonOptions)
                     ?? throw new WcagCheckerException("Ongeldig JSON-rapport ontvangen.", 0);

        var status = DetermineStatus(report);

        return new CheckResult { Report = report, Status = status };
    }

    /// <summary>
    /// Controleert meerdere bestanden en retourneert de resultaten.
    /// </summary>
    public async Task<Dictionary<string, CheckResult>> CheckMultipleAsync(
        IEnumerable<string> filePaths,
        IProgress<string>? progress = null)
    {
        var results = new Dictionary<string, CheckResult>();
        var files = filePaths.ToList();

        for (int i = 0; i < files.Count; i++)
        {
            var file = files[i];
            progress?.Report($"Controleren {i + 1}/{files.Count}: {Path.GetFileName(file)}");

            try
            {
                results[file] = await CheckDocumentAsync(file);
            }
            catch (Exception ex)
            {
                // Maak een error-rapport voor dit bestand
                results[file] = new CheckResult
                {
                    Report = CreateErrorReport(file, ex.Message),
                    Status = WcagStatus.FAIL
                };
            }
        }

        return results;
    }

    /// <summary>
    /// Test of het NiFi-endpoint bereikbaar is.
    /// </summary>
    public async Task<(bool reachable, string message)> TestConnectionAsync()
    {
        try
        {
            // Stuur een simpele GET — NiFi ListenHTTP antwoordt ook
            // op GET met een status
            var uri = new Uri(_settings.Endpoint);
            var baseUri = $"{uri.Scheme}://{uri.Authority}";

            using var cts = new CancellationTokenSource(TimeSpan.FromSeconds(10));
            var response = await _http.GetAsync(baseUri, cts.Token);

            return (true,
                $"NiFi bereikbaar op {uri.Authority} (status {(int)response.StatusCode})");
        }
        catch (TaskCanceledException)
        {
            return (false, "Timeout: NiFi reageerde niet binnen 10 seconden.");
        }
        catch (HttpRequestException ex)
        {
            return (false, $"Kan geen verbinding maken: {ex.Message}");
        }
        catch (Exception ex)
        {
            return (false, $"Onverwachte fout: {ex.Message}");
        }
    }

    private static WcagStatus DetermineStatus(WcagReport report)
    {
        if (report.Summary is null) return WcagStatus.REVIEW;
        if (report.Summary.Errors > 0) return WcagStatus.FAIL;
        if (report.Summary.Warnings > 0) return WcagStatus.REVIEW;
        return WcagStatus.PASS;
    }

    private static WcagReport CreateErrorReport(string filePath, string errorMessage)
    {
        return new WcagReport
        {
            DocumentId = Path.GetFileName(filePath),
            SourceApplication = "windows-explorer",
            Timestamp = DateTime.UtcNow.ToString("O"),
            Summary = new WcagSummary
            {
                Errors = 1,
                TotalFindings = 1,
                WcagCriteriaAffected = 0
            },
            Findings =
            [
                new WcagFinding
                {
                    CheckId = "CONNECTION_ERROR",
                    Severity = Severity.ERROR,
                    WcagCriterion = "n.v.t.",
                    WcagLevel = "",
                    Message = $"Fout bij verwerking: {errorMessage}",
                    Suggestion = "Controleer of de NiFi-service draait en bereikbaar is."
                }
            ]
        };
    }

    public void Dispose() => _http.Dispose();
}

// ─── Custom Exception ────────────────────────────────────────────────────────

public class WcagCheckerException : Exception
{
    public int StatusCode { get; }

    public WcagCheckerException(string message, int statusCode)
        : base(message)
    {
        StatusCode = statusCode;
    }
}
