// ─────────────────────────────────────────────────────────────────────────────
// NlOverheid.Wcag.Explorer — Resultaat Formulier (enkel document)
//
// Toont een overzicht van WCAG-bevindingen na controle van één document.
// Bevindingen worden gegroepeerd op severity en zijn klikbaar voor details.
// ─────────────────────────────────────────────────────────────────────────────

using NlOverheid.Wcag.Explorer.NifiClient;

namespace NlOverheid.Wcag.Explorer.UI;

/// <summary>
/// Formulier dat het WCAG-rapport toont voor een enkel document.
/// </summary>
public sealed class ResultForm : Form
{
    private readonly string _filePath;
    private readonly CheckResult _result;

    public ResultForm(string filePath, CheckResult result)
    {
        _filePath = filePath;
        _result = result;
        InitializeComponent();
        PopulateResults();
    }

    // ─── UI Componenten ──────────────────────────────────────────────────

    private Panel _headerPanel = null!;
    private Label _statusLabel = null!;
    private Label _summaryLabel = null!;
    private Label _fileLabel = null!;
    private TabControl _tabs = null!;
    private TabPage _tabAll = null!;
    private TabPage _tabErrors = null!;
    private TabPage _tabWarnings = null!;
    private TabPage _tabInfo = null!;
    private ListView _listAll = null!;
    private ListView _listErrors = null!;
    private ListView _listWarnings = null!;
    private ListView _listInfo = null!;
    private Panel _detailPanel = null!;
    private Label _detailTitle = null!;
    private TextBox _detailText = null!;
    private Button _closeButton = null!;
    private Button _saveButton = null!;

    private void InitializeComponent()
    {
        Text = "WCAG Toegankelijkheidsrapport";
        Size = new System.Drawing.Size(780, 620);
        MinimumSize = new System.Drawing.Size(640, 480);
        StartPosition = FormStartPosition.CenterScreen;
        Font = new System.Drawing.Font("Segoe UI", 9F);

        // ─── Header ─────────────────────────────────────────────────
        _headerPanel = new Panel
        {
            Dock = DockStyle.Top,
            Height = 90,
            Padding = new Padding(16, 12, 16, 12)
        };

        _fileLabel = new Label
        {
            AutoSize = true,
            Location = new System.Drawing.Point(16, 12),
            Font = new System.Drawing.Font("Segoe UI", 9F),
            ForeColor = System.Drawing.Color.Gray
        };

        _statusLabel = new Label
        {
            AutoSize = true,
            Location = new System.Drawing.Point(16, 32),
            Font = new System.Drawing.Font("Segoe UI", 14F, System.Drawing.FontStyle.Bold)
        };

        _summaryLabel = new Label
        {
            AutoSize = true,
            Location = new System.Drawing.Point(16, 62),
            Font = new System.Drawing.Font("Segoe UI", 9F)
        };

        _headerPanel.Controls.AddRange([_fileLabel, _statusLabel, _summaryLabel]);

        // ─── Tabs met bevindingen ───────────────────────────────────
        _tabs = new TabControl
        {
            Dock = DockStyle.Fill
        };

        _tabAll = new TabPage("Alle bevindingen");
        _tabErrors = new TabPage("Fouten");
        _tabWarnings = new TabPage("Waarschuwingen");
        _tabInfo = new TabPage("Informatie");

        _listAll = CreateFindingListView();
        _listErrors = CreateFindingListView();
        _listWarnings = CreateFindingListView();
        _listInfo = CreateFindingListView();

        _tabAll.Controls.Add(_listAll);
        _tabErrors.Controls.Add(_listErrors);
        _tabWarnings.Controls.Add(_listWarnings);
        _tabInfo.Controls.Add(_listInfo);

        _tabs.TabPages.AddRange([_tabAll, _tabErrors, _tabWarnings, _tabInfo]);

        // ─── Detail panel (onderaan) ────────────────────────────────
        _detailPanel = new Panel
        {
            Dock = DockStyle.Bottom,
            Height = 130,
            Padding = new Padding(16, 8, 16, 8),
            BorderStyle = BorderStyle.FixedSingle
        };

        _detailTitle = new Label
        {
            Dock = DockStyle.Top,
            Height = 24,
            Font = new System.Drawing.Font("Segoe UI", 9F, System.Drawing.FontStyle.Bold),
            Text = "Selecteer een bevinding voor details"
        };

        _detailText = new TextBox
        {
            Dock = DockStyle.Fill,
            Multiline = true,
            ReadOnly = true,
            ScrollBars = ScrollBars.Vertical,
            BorderStyle = BorderStyle.None,
            BackColor = System.Drawing.SystemColors.Control
        };

        _detailPanel.Controls.Add(_detailText);
        _detailPanel.Controls.Add(_detailTitle);

        // ─── Knoppen ────────────────────────────────────────────────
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

        _saveButton = new Button
        {
            Text = "Rapport opslaan...",
            AutoSize = true
        };
        _saveButton.Click += OnSaveClicked;

        buttonPanel.Controls.AddRange([_closeButton, _saveButton]);

        // ─── Assemblage ─────────────────────────────────────────────
        Controls.Add(_tabs);
        Controls.Add(_detailPanel);
        Controls.Add(buttonPanel);
        Controls.Add(_headerPanel);

        AcceptButton = _closeButton;
    }

    /// <summary>
    /// Maakt een ListView aan voor bevindingen met de standaard kolommen.
    /// </summary>
    private ListView CreateFindingListView()
    {
        var lv = new ListView
        {
            Dock = DockStyle.Fill,
            View = View.Details,
            FullRowSelect = true,
            GridLines = true,
            HeaderStyle = ColumnHeaderStyle.Nonclickable
        };

        lv.Columns.AddRange([
            new ColumnHeader { Text = "",           Width = 30  },
            new ColumnHeader { Text = "WCAG",       Width = 60  },
            new ColumnHeader { Text = "Niveau",     Width = 50  },
            new ColumnHeader { Text = "Beschrijving", Width = 380 },
            new ColumnHeader { Text = "Locatie",    Width = 150 }
        ]);

        lv.SelectedIndexChanged += OnFindingSelected;
        return lv;
    }

    /// <summary>
    /// Vult de UI met de resultaten uit het rapport.
    /// </summary>
    private void PopulateResults()
    {
        var report = _result.Report;
        var summary = report.Summary;

        // Header
        _fileLabel.Text = Path.GetFileName(_filePath);

        _statusLabel.Text = _result.Status switch
        {
            WcagStatus.PASS   => "✅  Geen problemen gevonden",
            WcagStatus.REVIEW => "⚠️  Waarschuwingen gevonden",
            WcagStatus.FAIL   => "❌  Fouten gevonden",
            _                 => "—"
        };

        _statusLabel.ForeColor = _result.Status switch
        {
            WcagStatus.PASS   => System.Drawing.Color.FromArgb(22, 128, 57),
            WcagStatus.REVIEW => System.Drawing.Color.FromArgb(180, 120, 0),
            WcagStatus.FAIL   => System.Drawing.Color.FromArgb(200, 40, 40),
            _                 => System.Drawing.Color.Black
        };

        _summaryLabel.Text = summary is not null
            ? $"{summary.Errors} fouten  •  {summary.Warnings} waarschuwingen  •  " +
              $"{summary.Infos} informatief  •  {summary.WcagCriteriaAffected} WCAG-criteria geraakt"
            : "Geen samenvatting beschikbaar";

        // Tab-titels met aantallen
        _tabAll.Text = $"Alle ({report.Findings.Count})";
        _tabErrors.Text = $"Fouten ({summary?.Errors ?? 0})";
        _tabWarnings.Text = $"Waarschuwingen ({summary?.Warnings ?? 0})";
        _tabInfo.Text = $"Informatie ({summary?.Infos ?? 0})";

        // Vul de lijsten
        foreach (var finding in report.Findings)
        {
            var item = CreateListViewItem(finding);
            _listAll.Items.Add(item);

            switch (finding.Severity)
            {
                case Severity.ERROR:
                    _listErrors.Items.Add((ListViewItem)item.Clone());
                    break;
                case Severity.WARNING:
                    _listWarnings.Items.Add((ListViewItem)item.Clone());
                    break;
                case Severity.INFO:
                    _listInfo.Items.Add((ListViewItem)item.Clone());
                    break;
            }
        }
    }

    private static ListViewItem CreateListViewItem(WcagFinding finding)
    {
        var locationText = finding.Location?.TextSnippet
            ?? finding.Location?.ImageName
            ?? finding.Location?.Type
            ?? "—";

        // Truncate lange locatietekst
        if (locationText.Length > 50)
            locationText = string.Concat(locationText.AsSpan(0, 47), "...");

        var item = new ListViewItem(finding.SeverityIcon);
        item.SubItems.Add(finding.WcagCriterion);
        item.SubItems.Add(finding.WcagLevel);
        item.SubItems.Add(finding.Message);
        item.SubItems.Add(locationText);
        item.Tag = finding;

        // Kleur per severity
        item.ForeColor = finding.Severity switch
        {
            Severity.ERROR   => System.Drawing.Color.FromArgb(180, 30, 30),
            Severity.WARNING => System.Drawing.Color.FromArgb(150, 100, 0),
            _                => System.Drawing.Color.FromArgb(60, 60, 60)
        };

        return item;
    }

    // ─── Events ──────────────────────────────────────────────────────────

    private void OnFindingSelected(object? sender, EventArgs e)
    {
        if (sender is not ListView lv || lv.SelectedItems.Count == 0)
            return;

        var finding = lv.SelectedItems[0].Tag as WcagFinding;
        if (finding is null) return;

        _detailTitle.Text = $"{finding.SeverityIcon}  [{finding.WcagCriterion}] {finding.CheckId}";

        _detailText.Text =
            $"Beschrijving: {finding.Message}\r\n\r\n" +
            $"Aanbeveling: {finding.Suggestion}\r\n\r\n" +
            (finding.Location?.TextSnippet is not null
                ? $"Locatie: \"{finding.Location.TextSnippet}\"\r\n"
                : "") +
            (finding.Location?.ImageName is not null
                ? $"Afbeelding: {finding.Location.ImageName}\r\n"
                : "") +
            $"WCAG Criterium: {finding.WcagCriterion} (Niveau {finding.WcagLevel})";
    }

    private void OnSaveClicked(object? sender, EventArgs e)
    {
        using var dialog = new SaveFileDialog
        {
            Title = "WCAG-rapport opslaan",
            Filter = "JSON bestanden|*.json|Alle bestanden|*.*",
            FileName = Path.GetFileNameWithoutExtension(_filePath) + ".wcag-rapport.json",
            InitialDirectory = Path.GetDirectoryName(_filePath) ?? ""
        };

        if (dialog.ShowDialog() == DialogResult.OK)
        {
            try
            {
                var json = System.Text.Json.JsonSerializer.Serialize(
                    _result.Report,
                    new System.Text.Json.JsonSerializerOptions { WriteIndented = true });
                File.WriteAllText(dialog.FileName, json);

                MessageBox.Show(
                    $"Rapport opgeslagen als:\n{dialog.FileName}",
                    "WCAG — Rapport opgeslagen",
                    MessageBoxButtons.OK,
                    MessageBoxIcon.Information);
            }
            catch (Exception ex)
            {
                MessageBox.Show(
                    $"Fout bij opslaan:\n{ex.Message}",
                    "WCAG — Fout",
                    MessageBoxButtons.OK,
                    MessageBoxIcon.Error);
            }
        }
    }
}
