// ─────────────────────────────────────────────────────────────────────────────
// NlOverheid.Wcag.Explorer — Voortgang Formulier
//
// Klein venster dat voortgang toont tijdens de WCAG-controle.
// Wordt getoond terwijl het bestand naar NiFi wordt verstuurd en verwerkt.
// ─────────────────────────────────────────────────────────────────────────────

namespace NlOverheid.Wcag.Explorer.UI;

/// <summary>
/// Voortgangsvenster met animatie en statusmelding.
/// </summary>
public sealed class ProgressForm : Form
{
    private Label _statusLabel = null!;
    private ProgressBar _progressBar = null!;
    private readonly int _fileCount;

    public ProgressForm(int fileCount)
    {
        _fileCount = fileCount;
        InitializeComponent();
    }

    private void InitializeComponent()
    {
        Text = "WCAG Controle";
        Size = new System.Drawing.Size(420, 140);
        FormBorderStyle = FormBorderStyle.FixedDialog;
        MaximizeBox = false;
        MinimizeBox = false;
        StartPosition = FormStartPosition.CenterScreen;
        ControlBox = false;
        Font = new System.Drawing.Font("Segoe UI", 9F);

        var titleLabel = new Label
        {
            Text = _fileCount > 1
                ? $"WCAG-controle uitvoeren op {_fileCount} bestanden..."
                : "WCAG-controle uitvoeren...",
            Location = new System.Drawing.Point(20, 15),
            AutoSize = true,
            Font = new System.Drawing.Font("Segoe UI", 10F, System.Drawing.FontStyle.Bold)
        };

        _statusLabel = new Label
        {
            Text = "Verbinden met NiFi...",
            Location = new System.Drawing.Point(20, 45),
            Size = new System.Drawing.Size(360, 20),
            ForeColor = System.Drawing.Color.Gray
        };

        _progressBar = new ProgressBar
        {
            Location = new System.Drawing.Point(20, 72),
            Size = new System.Drawing.Size(360, 20),
            Style = ProgressBarStyle.Marquee,
            MarqueeAnimationSpeed = 30
        };

        Controls.AddRange([titleLabel, _statusLabel, _progressBar]);
    }

    /// <summary>
    /// Werk de statusmelding bij (thread-safe).
    /// </summary>
    public void UpdateStatus(string message)
    {
        if (InvokeRequired)
        {
            Invoke(() => _statusLabel.Text = message);
        }
        else
        {
            _statusLabel.Text = message;
        }
    }
}
