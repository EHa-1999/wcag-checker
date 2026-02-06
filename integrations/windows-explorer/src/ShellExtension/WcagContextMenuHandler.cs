// ─────────────────────────────────────────────────────────────────────────────
// NlOverheid.Wcag.Explorer — Windows Verkenner Context Menu Handler
//
// SharpShell-gebaseerde context menu extensie die een "WCAG Controleren"
// optie toevoegt aan het rechtermuisknopmenu voor .docx bestanden.
//
// Functioneert in:
//   - Windows 10: direct in het contextmenu
//   - Windows 11: onder "Meer opties weergeven" (klassiek contextmenu)
//     + in het nieuwe contextmenu via de Sparse Package (apart geïnstalleerd)
// ─────────────────────────────────────────────────────────────────────────────

using System.Runtime.InteropServices;
using SharpShell.Attributes;
using SharpShell.SharpContextMenu;

using NlOverheid.Wcag.Explorer.NifiClient;
using NlOverheid.Wcag.Explorer.UI;

namespace NlOverheid.Wcag.Explorer.ShellExtension;

/// <summary>
/// Context menu handler voor .docx bestanden.
/// Voegt de opties "WCAG Controleren" en "WCAG Instellingen" toe
/// aan het rechtermuisknopmenu in Windows Verkenner.
/// </summary>
[ComVisible(true)]
[Guid("A7B3C4D5-E6F7-4A8B-9C0D-1E2F3A4B5C6D")]
[COMServerAssociation(AssociationType.ClassOfExtension, ".docx")]
public class WcagContextMenuHandler : SharpContextMenu
{
    // Ondersteunde bestandsextensies
    private static readonly HashSet<string> SupportedExtensions = new(StringComparer.OrdinalIgnoreCase)
    {
        ".docx"
    };

    /// <summary>
    /// Bepaalt of het contextmenu getoond moet worden.
    /// Alleen zichtbaar als alle geselecteerde bestanden .docx zijn.
    /// </summary>
    protected override bool CanShowMenu()
    {
        return SelectedItemPaths.Any() &&
               SelectedItemPaths.All(path =>
                   SupportedExtensions.Contains(Path.GetExtension(path)));
    }

    /// <summary>
    /// Bouwt het contextmenu op.
    /// </summary>
    protected override ContextMenuStrip CreateMenu()
    {
        var menu = new ContextMenuStrip();
        var fileCount = SelectedItemPaths.Count();
        var isMultiple = fileCount > 1;

        // ─── Hoofdmenu-item: WCAG Controle ──────────────────────────────
        var checkItem = new ToolStripMenuItem
        {
            Text = isMultiple
                ? $"WCAG Controleren ({fileCount} bestanden)"
                : "WCAG Controleren",
            ToolTipText = "Controleer document(en) op WCAG 2.1 AA toegankelijkheid"
        };

        // Probeer icoon te laden
        try
        {
            using var stream = GetType().Assembly.GetManifestResourceStream("wcag-check.ico");
            if (stream != null)
                checkItem.Image = new System.Drawing.Icon(stream, 16, 16).ToBitmap();
        }
        catch
        {
            // Geen icoon — niet kritiek
        }

        checkItem.Click += OnCheckClicked;

        // ─── Submenu: Controle met rapport opslaan ──────────────────────
        var checkAndSaveItem = new ToolStripMenuItem
        {
            Text = "Controleren en rapport opslaan",
            ToolTipText = "Controleer en sla het JSON-rapport op naast het document"
        };
        checkAndSaveItem.Click += OnCheckAndSaveClicked;

        // ─── Submenu: Instellingen ──────────────────────────────────────
        var settingsItem = new ToolStripMenuItem
        {
            Text = "WCAG Instellingen...",
            ToolTipText = "Configureer het NiFi-endpoint en andere opties"
        };
        settingsItem.Click += OnSettingsClicked;

        // ─── Submenu: Verbinding testen ─────────────────────────────────
        var testItem = new ToolStripMenuItem
        {
            Text = "Verbinding testen",
            ToolTipText = "Test of de NiFi-service bereikbaar is"
        };
        testItem.Click += OnTestConnectionClicked;

        // Bouw de menustructuur op
        var wcagMenu = new ToolStripMenuItem("WCAG Toegankelijkheid");

        try
        {
            using var stream = GetType().Assembly.GetManifestResourceStream("wcag-check.ico");
            if (stream != null)
                wcagMenu.Image = new System.Drawing.Icon(stream, 16, 16).ToBitmap();
        }
        catch { }

        wcagMenu.DropDownItems.AddRange([
            checkItem,
            checkAndSaveItem,
            new ToolStripSeparator(),
            testItem,
            settingsItem
        ]);

        menu.Items.Add(wcagMenu);
        return menu;
    }

    // ─── Event Handlers ──────────────────────────────────────────────────────

    /// <summary>
    /// Controleert de geselecteerde bestanden en toont het resultaat.
    /// </summary>
    private async void OnCheckClicked(object? sender, EventArgs e)
    {
        await RunCheckAsync(saveReport: false);
    }

    /// <summary>
    /// Controleert en slaat het rapport op als JSON naast het document.
    /// </summary>
    private async void OnCheckAndSaveClicked(object? sender, EventArgs e)
    {
        await RunCheckAsync(saveReport: true);
    }

    /// <summary>
    /// Opent het instellingenvenster.
    /// </summary>
    private void OnSettingsClicked(object? sender, EventArgs e)
    {
        using var form = new SettingsForm();
        form.ShowDialog();
    }

    /// <summary>
    /// Test de verbinding met NiFi.
    /// </summary>
    private async void OnTestConnectionClicked(object? sender, EventArgs e)
    {
        using var client = new WcagCheckerClient();
        var (reachable, message) = await client.TestConnectionAsync();

        MessageBox.Show(
            message,
            "WCAG — Verbindingstest",
            MessageBoxButtons.OK,
            reachable ? MessageBoxIcon.Information : MessageBoxIcon.Warning);
    }

    // ─── Kernlogica ──────────────────────────────────────────────────────────

    /// <summary>
    /// Voert de WCAG-controle uit op alle geselecteerde bestanden.
    /// </summary>
    private async Task RunCheckAsync(bool saveReport)
    {
        var files = SelectedItemPaths.ToList();

        // Toon voortgangsvenster
        using var progressForm = new ProgressForm(files.Count);
        progressForm.Show();

        try
        {
            using var client = new WcagCheckerClient();
            var progress = new Progress<string>(msg => progressForm.UpdateStatus(msg));

            if (files.Count == 1)
            {
                // Enkel bestand
                var result = await client.CheckDocumentAsync(files[0], progress);
                progressForm.Close();

                if (saveReport)
                    SaveJsonReport(files[0], result.Report);

                ShowResultForm(files[0], result);
            }
            else
            {
                // Meerdere bestanden
                var results = await client.CheckMultipleAsync(files, progress);
                progressForm.Close();

                if (saveReport)
                {
                    foreach (var (path, result) in results)
                        SaveJsonReport(path, result.Report);
                }

                ShowMultiResultForm(results);
            }
        }
        catch (WcagCheckerException ex)
        {
            progressForm.Close();
            MessageBox.Show(
                $"Fout bij WCAG-controle:\n\n{ex.Message}",
                "WCAG — Fout",
                MessageBoxButtons.OK,
                MessageBoxIcon.Error);
        }
        catch (Exception ex)
        {
            progressForm.Close();
            MessageBox.Show(
                $"Onverwachte fout:\n\n{ex.Message}",
                "WCAG — Fout",
                MessageBoxButtons.OK,
                MessageBoxIcon.Error);
        }
    }

    /// <summary>
    /// Slaat het JSON-rapport op naast het originele document.
    /// Voorbeeld: document.docx → document.wcag-rapport.json
    /// </summary>
    private static void SaveJsonReport(string documentPath, WcagReport report)
    {
        try
        {
            var dir = Path.GetDirectoryName(documentPath) ?? ".";
            var name = Path.GetFileNameWithoutExtension(documentPath);
            var reportPath = Path.Combine(dir, $"{name}.wcag-rapport.json");

            var json = System.Text.Json.JsonSerializer.Serialize(report,
                new System.Text.Json.JsonSerializerOptions { WriteIndented = true });
            File.WriteAllText(reportPath, json);
        }
        catch
        {
            // Niet kritiek — gebruiker ziet het rapport al in de UI
        }
    }

    /// <summary>
    /// Toont het resultaatvenster voor een enkel bestand.
    /// </summary>
    private static void ShowResultForm(string filePath, CheckResult result)
    {
        using var form = new ResultForm(filePath, result);
        form.ShowDialog();
    }

    /// <summary>
    /// Toont het overzichtsvenster voor meerdere bestanden.
    /// </summary>
    private static void ShowMultiResultForm(Dictionary<string, CheckResult> results)
    {
        using var form = new MultiResultForm(results);
        form.ShowDialog();
    }
}
