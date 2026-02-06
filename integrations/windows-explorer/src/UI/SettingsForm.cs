// ─────────────────────────────────────────────────────────────────────────────
// NlOverheid.Wcag.Explorer — Instellingen Formulier
//
// Configuratie van het NiFi-endpoint en timeout.
// Instellingen worden opgeslagen in %LOCALAPPDATA%\WcagExplorer\settings.json
// ─────────────────────────────────────────────────────────────────────────────

using NlOverheid.Wcag.Explorer.NifiClient;

namespace NlOverheid.Wcag.Explorer.UI;

/// <summary>
/// Formulier voor het configureren van de NiFi-verbinding.
/// </summary>
public sealed class SettingsForm : Form
{
    private TextBox _endpointTextBox = null!;
    private NumericUpDown _timeoutUpDown = null!;
    private Button _testButton = null!;
    private Button _saveButton = null!;
    private Button _cancelButton = null!;
    private Label _statusLabel = null!;

    public SettingsForm()
    {
        InitializeComponent();
        LoadSettings();
    }

    private void InitializeComponent()
    {
        Text = "WCAG Instellingen";
        Size = new System.Drawing.Size(520, 280);
        FormBorderStyle = FormBorderStyle.FixedDialog;
        MaximizeBox = false;
        MinimizeBox = false;
        StartPosition = FormStartPosition.CenterScreen;
        Font = new System.Drawing.Font("Segoe UI", 9F);

        // ─── Endpoint ───────────────────────────────────────────────
        var endpointLabel = new Label
        {
            Text = "NiFi Endpoint URL:",
            Location = new System.Drawing.Point(20, 20),
            AutoSize = true
        };

        _endpointTextBox = new TextBox
        {
            Location = new System.Drawing.Point(20, 42),
            Size = new System.Drawing.Size(460, 23)
        };

        // ─── Timeout ────────────────────────────────────────────────
        var timeoutLabel = new Label
        {
            Text = "Timeout (seconden):",
            Location = new System.Drawing.Point(20, 78),
            AutoSize = true
        };

        _timeoutUpDown = new NumericUpDown
        {
            Location = new System.Drawing.Point(20, 100),
            Size = new System.Drawing.Size(100, 23),
            Minimum = 10,
            Maximum = 300,
            Value = 60,
            Increment = 10
        };

        // ─── Status ─────────────────────────────────────────────────
        _statusLabel = new Label
        {
            Location = new System.Drawing.Point(20, 140),
            Size = new System.Drawing.Size(460, 20),
            ForeColor = System.Drawing.Color.Gray
        };

        // ─── Knoppen ────────────────────────────────────────────────
        _testButton = new Button
        {
            Text = "Verbinding testen",
            Location = new System.Drawing.Point(20, 195),
            AutoSize = true
        };
        _testButton.Click += OnTestClicked;

        _saveButton = new Button
        {
            Text = "Opslaan",
            Location = new System.Drawing.Point(310, 195),
            Size = new System.Drawing.Size(80, 30),
            DialogResult = DialogResult.OK
        };
        _saveButton.Click += OnSaveClicked;

        _cancelButton = new Button
        {
            Text = "Annuleren",
            Location = new System.Drawing.Point(400, 195),
            Size = new System.Drawing.Size(80, 30),
            DialogResult = DialogResult.Cancel
        };

        Controls.AddRange([
            endpointLabel, _endpointTextBox,
            timeoutLabel, _timeoutUpDown,
            _statusLabel,
            _testButton, _saveButton, _cancelButton
        ]);

        AcceptButton = _saveButton;
        CancelButton = _cancelButton;
    }

    private void LoadSettings()
    {
        var settings = NifiSettings.Load();
        _endpointTextBox.Text = settings.Endpoint;
        _timeoutUpDown.Value = Math.Clamp(settings.TimeoutSeconds, 10, 300);
    }

    private void OnSaveClicked(object? sender, EventArgs e)
    {
        var settings = new NifiSettings
        {
            Endpoint = _endpointTextBox.Text.Trim(),
            TimeoutSeconds = (int)_timeoutUpDown.Value
        };
        settings.Save();
    }

    private async void OnTestClicked(object? sender, EventArgs e)
    {
        _testButton.Enabled = false;
        _statusLabel.Text = "Verbinding testen...";
        _statusLabel.ForeColor = System.Drawing.Color.Gray;

        var tempSettings = new NifiSettings
        {
            Endpoint = _endpointTextBox.Text.Trim(),
            TimeoutSeconds = (int)_timeoutUpDown.Value
        };

        using var client = new WcagCheckerClient(tempSettings);
        var (reachable, message) = await client.TestConnectionAsync();

        _statusLabel.Text = message;
        _statusLabel.ForeColor = reachable
            ? System.Drawing.Color.FromArgb(22, 128, 57)
            : System.Drawing.Color.FromArgb(200, 40, 40);
        _testButton.Enabled = true;
    }
}
