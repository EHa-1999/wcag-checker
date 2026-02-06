// ─────────────────────────────────────────────────────────────────────────────
// NlOverheid.Wcag.Explorer — Multi-Resultaat Formulier
//
// Toont een overzicht wanneer meerdere documenten tegelijk zijn gecontroleerd.
// Elke rij toont de bestandsnaam, status en aantallen. Dubbelklik opent het
// gedetailleerde rapport voor dat bestand.
// ─────────────────────────────────────────────────────────────────────────────

using NlOverheid.Wcag.Explorer.NifiClient;

namespace NlOverheid.Wcag.Explorer.UI;

/// <summary>
/// Overzichtsformulier voor meerdere WCAG-controleresultaten.
/// </summary>
public sealed class MultiResultForm : Form
{
    private readonly Dictionary<string, CheckResult> _results;

    public MultiResultForm(Dictionary<string, CheckResult> results)
    {
        _results = results;
        InitializeComponent();
        PopulateResults();
    }

    private Panel _headerPanel = null!;
    private Label _titleLabel = null!;
    private Label _summaryLabel = null!;
    private ListView _fileList = null!;
    private Button _closeButton = null!;
    private Button _saveAllButton = null!;

    private void InitializeComponent()
    {
        Text = "WCAG Toegankelijkheidscontrole — Overzicht";
        Size = new System.Drawing.Size(720, 500);
        MinimumSize = new System.Drawing.Size(560, 380);
        StartPosition = FormStartPosition.CenterScreen;
        Font = new System.Drawing.Font("Segoe UI", 9F);

        // Header
        _headerPanel = new Panel
        {
            Dock = DockStyle.Top,
            Height = 65,
            Padding = new Padding(16, 12, 16, 8)
        };

        _titleLabel = new Label
        {
            AutoSize = true,
            Location = new System.Drawing.Point(16, 12),
            Font = new System.Drawing.Font("Segoe UI", 13F, System.Drawing.FontStyle.Bold),
            Text = "WCAG Controle — Meerdere bestanden"
        };

        _summaryLabel = new Label
        {
            AutoSize = true,
            Location = new System.Drawing.Point(16, 40),
            Font = new System.Drawing.Font("Segoe UI", 9F),
            ForeColor = System.Drawing.Color.Gray
        };

        _headerPanel.Controls.AddRange([_titleLabel, _summaryLabel]);

        // Bestandslijst
        _fileList = new ListView
        {
            Dock = DockStyle.Fill,
            View = View.Details,
            FullRowSelect = true,
            GridLines = true,
            HeaderStyle = ColumnHeaderStyle.Nonclickable
        };

        _fileList.Columns.AddRange([
            new ColumnHeader { Text = "Status",        Width = 60  },
            new ColumnHeader { Text = "Bestand",       Width = 250 },
            new ColumnHeader { Text = "Fouten",        Width = 70  },
            new ColumnHeader { Text = "Waarschuwingen", Width = 110 },
            new ColumnHeader { Text = "Info",          Width = 60  },
            new ColumnHeader { Text = "Totaal",        Width = 70  }
        ]);

        _fileList.DoubleClick += OnFileDoubleClicked;

        // Hint label
        var hintLabel = new Label
        {
            Dock = DockStyle.Bottom,
            Height = 24,
            Text = "Dubbelklik op een bestand om het gedetailleerde rapport te openen.",
            ForeColor = System.Drawing.Color.Gray,
            Padding = new Padding(16, 4, 16, 4)
        };

        // Knoppen
        var buttonPanel = new FlowLayoutPanel
        {
            Dock = DockStyle.Bottom,
            Height = 45,
            FlowDirection = FlowDirection.RightToLeft,
            Padding = new Padding(8)
        };

        _closeButton = new Button
        {
            Text = "Sluiten",
            AutoSize = true,
            DialogResult = DialogResult.OK
        };

        _saveAllButton = new Button
        {
            Text = "Alle rapporten opslaan",
            AutoSize = true
        };
        _saveAllButton.Click += OnSaveAllClicked;

        buttonPanel.Controls.AddRange([_closeButton, _saveAllButton]);

        Controls.Add(_fileList);
        Controls.Add(hintLabel);
        Controls.Add(buttonPanel);
        Controls.Add(_headerPanel);

        AcceptButton = _closeButton;
    }

    private void PopulateResults()
    {
        var totalErrors = 0;
        var totalWarnings = 0;
        var failCount = 0;

        foreach (var (path, result) in _results)
        {
            var summary = result.Report.Summary;
            var errors = summary?.Errors ?? 0;
            var warnings = summary?.Warnings ?? 0;
            var infos = summary?.Infos ?? 0;
            var total = summary?.TotalFindings ?? 0;

            totalErrors += errors;
            totalWarnings += warnings;
            if (result.Status == WcagStatus.FAIL) failCount++;

            var statusText = result.Status switch
            {
                WcagStatus.PASS   => "✅",
                WcagStatus.REVIEW => "⚠️",
                WcagStatus.FAIL   => "❌",
                _                 => "—"
            };

            var item = new ListViewItem(statusText);
            item.SubItems.Add(Path.GetFileName(path));
            item.SubItems.Add(errors.ToString());
            item.SubItems.Add(warnings.ToString());
            item.SubItems.Add(infos.ToString());
            item.SubItems.Add(total.ToString());
            item.Tag = path;

            item.ForeColor = result.Status switch
            {
                WcagStatus.FAIL   => System.Drawing.Color.FromArgb(180, 30, 30),
                WcagStatus.REVIEW => System.Drawing.Color.FromArgb(150, 100, 0),
                _                 => System.Drawing.Color.FromArgb(60, 60, 60)
            };

            _fileList.Items.Add(item);
        }

        _summaryLabel.Text =
            $"{_results.Count} bestanden gecontroleerd  •  " +
            $"{failCount} met fouten  •  " +
            $"{totalErrors} fouten totaal  •  " +
            $"{totalWarnings} waarschuwingen totaal";
    }

    private void OnFileDoubleClicked(object? sender, EventArgs e)
    {
        if (_fileList.SelectedItems.Count == 0) return;

        var path = _fileList.SelectedItems[0].Tag as string;
        if (path is null || !_results.TryGetValue(path, out var result)) return;

        using var form = new ResultForm(path, result);
        form.ShowDialog();
    }

    private void OnSaveAllClicked(object? sender, EventArgs e)
    {
        using var dialog = new FolderBrowserDialog
        {
            Description = "Kies een map om de WCAG-rapporten op te slaan",
            UseDescriptionForTitle = true
        };

        if (dialog.ShowDialog() != DialogResult.OK) return;

        var savedCount = 0;
        foreach (var (path, result) in _results)
        {
            try
            {
                var name = Path.GetFileNameWithoutExtension(path);
                var reportPath = Path.Combine(dialog.SelectedPath, $"{name}.wcag-rapport.json");
                var json = System.Text.Json.JsonSerializer.Serialize(
                    result.Report,
                    new System.Text.Json.JsonSerializerOptions { WriteIndented = true });
                File.WriteAllText(reportPath, json);
                savedCount++;
            }
            catch
            {
                // Ga door met de rest
            }
        }

        MessageBox.Show(
            $"{savedCount} van {_results.Count} rapporten opgeslagen in:\n{dialog.SelectedPath}",
            "WCAG — Rapporten opgeslagen",
            MessageBoxButtons.OK,
            MessageBoxIcon.Information);
    }
}
