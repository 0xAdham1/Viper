package com.viper.ui;

import burp.api.montoya.MontoyaApi;
import com.viper.engine.PayloadSet;
import com.viper.engine.payload.BitFlipperGenerator;
import com.viper.engine.payload.BruteForcerGenerator;
import com.viper.engine.payload.CaseModificationGenerator;
import com.viper.engine.payload.CharacterBlocksGenerator;
import com.viper.engine.payload.CharacterFrobberGenerator;
import com.viper.engine.payload.CharacterSubstitutionGenerator;
import com.viper.engine.payload.CopyOtherPayloadGenerator;
import com.viper.engine.payload.CustomIteratorGenerator;
import com.viper.engine.payload.DatesGenerator;
import com.viper.engine.payload.EcbBlockShufflerGenerator;
import com.viper.engine.payload.IllegalUnicodeGenerator;
import com.viper.engine.payload.NullPayloadsGenerator;
import com.viper.engine.payload.NumbersGenerator;
import com.viper.engine.payload.PayloadGenerator;
import com.viper.engine.payload.RuntimeFileGenerator;
import com.viper.engine.payload.SimpleListGenerator;
import com.viper.engine.payload.UsernameGeneratorGenerator;

import javax.swing.BorderFactory;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SpinnerNumberModel;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Toolkit;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.Transferable;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

/**
 * The full configuration UI for a single payload set: a payload-type dropdown
 * that card-swaps the type-specific config, plus an embedded
 * {@link ProcessingRulesPanel}. {@link #buildPayloadSet(String)} turns the
 * current UI state into an engine {@link PayloadSet}.
 */
final class PayloadSetPanel {

    /** UI payload types. */
    enum PayloadType {
        SIMPLE_LIST("Simple list"),
        RUNTIME_FILE("Runtime file"),
        NUMBERS("Numbers"),
        DATES("Dates"),
        BRUTE_FORCER("Brute forcer"),
        CHARACTER_SUBSTITUTION("Character substitution"),
        CUSTOM_ITERATOR("Custom iterator"),
        CASE_MODIFICATION("Case modification"),
        ILLEGAL_UNICODE("Illegal Unicode"),
        CHARACTER_BLOCKS("Character blocks"),
        NULL_PAYLOADS("Null payloads"),
        CHARACTER_FROBBER("Character frobber"),
        BIT_FLIPPER("Bit flipper"),
        USERNAME_GENERATOR("Username generator"),
        ECB_BLOCK_SHUFFLER("ECB block shuffler"),
        COPY_OTHER_PAYLOAD("Copy other payload");

        private final String label;

        PayloadType(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    private final MontoyaApi api;
    private final JPanel root = new JPanel(new BorderLayout(6, 6));
    private final JComboBox<PayloadType> typeBox = new JComboBox<>(PayloadType.values());
    private final CardLayout cards = new CardLayout();
    private final JPanel cardPanel = new JPanel(cards);
    private final ProcessingRulesPanel rulesPanel = new ProcessingRulesPanel();

    // Simple list.
    private final DefaultListModel<String> listModel = new DefaultListModel<>();
    private final JList<String> list = new JList<>(listModel);
    private final JTextField addField = new JTextField(14);

    // Runtime file.
    private final JTextField fileField = new JTextField(20);

    // Numbers.
    private final JComboBox<NumbersGenerator.Mode> numMode =
            new JComboBox<>(NumbersGenerator.Mode.values());
    private final JTextField numFrom = new JTextField("1", 6);
    private final JTextField numTo = new JTextField("100", 6);
    private final JTextField numStep = new JTextField("1", 6);
    private final JComboBox<NumbersGenerator.Base> numBase =
            new JComboBox<>(NumbersGenerator.Base.values());
    private final JSpinner numMinDigits = new JSpinner(new SpinnerNumberModel(0, 0, 32, 1));
    private final JSpinner numFractionDigits = new JSpinner(new SpinnerNumberModel(0, 0, 16, 1));

    // Dates.
    private final JTextField dateFrom = new JTextField("2026-01-01", 10);
    private final JTextField dateTo = new JTextField("2026-01-31", 10);
    private final JSpinner dateStep = new JSpinner(new SpinnerNumberModel(1, 1, Integer.MAX_VALUE, 1));
    private final JComboBox<DatesGenerator.Unit> dateUnit =
            new JComboBox<>(DatesGenerator.Unit.values());
    private final JTextField dateFormat = new JTextField("yyyy-MM-dd", 12);

    // Brute forcer.
    private final JTextField bruteCharset = new JTextField("abc", 16);
    private final JSpinner bruteMin = new JSpinner(new SpinnerNumberModel(1, 0, 64, 1));
    private final JSpinner bruteMax = new JSpinner(new SpinnerNumberModel(2, 0, 64, 1));

    // Character substitution.
    private final JTextArea subItems = new JTextArea(4, 16);
    private final JTextField subRules = new JTextField("e=3,a=@,o=0,i=1", 16);

    // Custom iterator (up to 8 positions).
    private static final int CUSTOM_ITERATOR_SLOTS = 8;
    private final JTextArea[] ciItems = new JTextArea[CUSTOM_ITERATOR_SLOTS];
    private final JTextField[] ciSeparators = new JTextField[CUSTOM_ITERATOR_SLOTS];

    // Case modification.
    private final JTextArea caseItems = new JTextArea(5, 16);
    private final JComboBox<CaseModificationGenerator.Mode> caseMode =
            new JComboBox<>(CaseModificationGenerator.Mode.values());

    // Illegal Unicode.
    private final JTextArea iuItems = new JTextArea(4, 16);
    private final JTextField iuMatch = new JTextField("/", 3);
    private final JTextField iuReplacement = new JTextField("2F", 6);
    private final JSpinner iuMaxBytes = new JSpinner(new SpinnerNumberModel(2, 2, 6, 1));
    private final JCheckBox iuLowercase = new JCheckBox("Lowercase hex", true);
    private final JCheckBox iuPercent = new JCheckBox("%-prefix", true);

    // Character blocks.
    private final JTextField cbBase = new JTextField("ABC", 12);
    private final JSpinner cbMin = new JSpinner(new SpinnerNumberModel(4, 0, 100000, 1));
    private final JSpinner cbMax = new JSpinner(new SpinnerNumberModel(16, 0, 100000, 1));
    private final JSpinner cbStep = new JSpinner(new SpinnerNumberModel(4, 1, 100000, 1));

    // Null payloads.
    private final JSpinner npCount = new JSpinner(new SpinnerNumberModel(10, 1, 1000000, 1));
    private final JCheckBox npIndefinite = new JCheckBox("Continue indefinitely", false);

    // Character frobber.
    private final JTextArea frobItems = new JTextArea(5, 16);

    // Bit flipper.
    private final JTextField bfSource = new JTextField("A", 16);
    private final JComboBox<BitFlipperGenerator.Format> bfFormat =
            new JComboBox<>(BitFlipperGenerator.Format.values());

    // Username generator.
    private final JTextArea ugItems = new JTextArea(4, 16);
    private final JSpinner ugCap = new JSpinner(new SpinnerNumberModel(10, 1, 100, 1));

    // ECB block shuffler.
    private final JTextField ecbInput = new JTextField(16);
    private final JSpinner ecbBlock = new JSpinner(new SpinnerNumberModel(16, 1, 256, 1));
    private final JComboBox<EcbBlockShufflerGenerator.Format> ecbFormat =
            new JComboBox<>(EcbBlockShufflerGenerator.Format.values());
    private final JTextArea ecbSamples = new JTextArea(3, 16);

    // Copy other payload.
    private final JSpinner copySource = new JSpinner(new SpinnerNumberModel(1, 1, 8, 1));

    PayloadSetPanel(MontoyaApi api, String title) {
        this.api = api;
        root.setBorder(BorderFactory.createTitledBorder(title));

        JPanel typeRow = new JPanel(new BorderLayout(6, 0));
        typeRow.add(new JLabel("Payload type:"), BorderLayout.WEST);
        typeRow.add(typeBox, BorderLayout.CENTER);
        typeBox.addActionListener(e -> showCard());

        cardPanel.add(buildSimpleListCard(), PayloadType.SIMPLE_LIST.name());
        cardPanel.add(buildRuntimeFileCard(), PayloadType.RUNTIME_FILE.name());
        cardPanel.add(buildNumbersCard(), PayloadType.NUMBERS.name());
        cardPanel.add(buildDatesCard(), PayloadType.DATES.name());
        cardPanel.add(buildBruteCard(), PayloadType.BRUTE_FORCER.name());
        cardPanel.add(buildSubstitutionCard(), PayloadType.CHARACTER_SUBSTITUTION.name());
        cardPanel.add(buildCustomIteratorCard(), PayloadType.CUSTOM_ITERATOR.name());
        cardPanel.add(buildCaseModificationCard(), PayloadType.CASE_MODIFICATION.name());
        cardPanel.add(buildIllegalUnicodeCard(), PayloadType.ILLEGAL_UNICODE.name());
        cardPanel.add(buildCharacterBlocksCard(), PayloadType.CHARACTER_BLOCKS.name());
        cardPanel.add(buildNullPayloadsCard(), PayloadType.NULL_PAYLOADS.name());
        cardPanel.add(buildFrobberCard(), PayloadType.CHARACTER_FROBBER.name());
        cardPanel.add(buildBitFlipperCard(), PayloadType.BIT_FLIPPER.name());
        cardPanel.add(buildUsernameCard(), PayloadType.USERNAME_GENERATOR.name());
        cardPanel.add(buildEcbCard(), PayloadType.ECB_BLOCK_SHUFFLER.name());
        cardPanel.add(buildCopyOtherCard(), PayloadType.COPY_OTHER_PAYLOAD.name());

        JPanel top = new JPanel(new BorderLayout(6, 6));
        top.add(typeRow, BorderLayout.NORTH);
        top.add(cardPanel, BorderLayout.CENTER);

        root.add(top, BorderLayout.CENTER);
        root.add(rulesPanel.component(), BorderLayout.SOUTH);
        showCard();
    }

    JComponent component() {
        return root;
    }

    private PayloadType selectedType() {
        return (PayloadType) typeBox.getSelectedItem();
    }

    private void showCard() {
        cards.show(cardPanel, selectedType().name());
    }

    // ------------------------------------------------------------------
    // Model building
    // ------------------------------------------------------------------

    /**
     * Build an engine {@link PayloadSet} from the current UI state.
     *
     * @throws IllegalArgumentException if a field is malformed (surfaced to the
     *         user by the preview action).
     */
    PayloadSet buildPayloadSet(String name) {
        PayloadGenerator generator = buildGenerator();
        return new PayloadSet(name, generator, rulesPanel.buildProcessors(),
                rulesPanel.urlEncodeChars());
    }

    private PayloadGenerator buildGenerator() {
        try {
            return switch (selectedType()) {
                case SIMPLE_LIST -> new SimpleListGenerator(currentListItems());
                case RUNTIME_FILE -> new RuntimeFileGenerator(Path.of(fileField.getText().trim()));
                case NUMBERS -> new NumbersGenerator(
                        (NumbersGenerator.Mode) numMode.getSelectedItem(),
                        new BigDecimal(numFrom.getText().trim()),
                        new BigDecimal(numTo.getText().trim()),
                        new BigDecimal(numStep.getText().trim()),
                        (NumbersGenerator.Base) numBase.getSelectedItem(),
                        (Integer) numMinDigits.getValue(),
                        (Integer) numFractionDigits.getValue());
                case DATES -> new DatesGenerator(
                        LocalDate.parse(dateFrom.getText().trim()),
                        LocalDate.parse(dateTo.getText().trim()),
                        (Integer) dateStep.getValue(),
                        (DatesGenerator.Unit) dateUnit.getSelectedItem(),
                        dateFormat.getText().trim());
                case BRUTE_FORCER -> new BruteForcerGenerator(
                        bruteCharset.getText(),
                        (Integer) bruteMin.getValue(),
                        (Integer) bruteMax.getValue());
                case CHARACTER_SUBSTITUTION -> new CharacterSubstitutionGenerator(
                        parseLines(subItems.getText()), parseSubstitutions(subRules.getText()));
                case CUSTOM_ITERATOR -> {
                    List<List<String>> positions = new ArrayList<>();
                    List<String> separators = new ArrayList<>();
                    for (int i = 0; i < CUSTOM_ITERATOR_SLOTS; i++) {
                        positions.add(parseLines(ciItems[i].getText()));
                        separators.add(ciSeparators[i].getText());
                    }
                    yield new CustomIteratorGenerator(positions, separators);
                }
                case CASE_MODIFICATION -> new CaseModificationGenerator(
                        parseLines(caseItems.getText()),
                        (CaseModificationGenerator.Mode) caseMode.getSelectedItem());
                case ILLEGAL_UNICODE -> new IllegalUnicodeGenerator(
                        parseLines(iuItems.getText()),
                        iuMatch.getText().isEmpty() ? '/' : iuMatch.getText().charAt(0),
                        parseCodePoint(iuReplacement.getText().trim()),
                        (Integer) iuMaxBytes.getValue(),
                        iuLowercase.isSelected(),
                        iuPercent.isSelected());
                case CHARACTER_BLOCKS -> new CharacterBlocksGenerator(
                        cbBase.getText(),
                        (Integer) cbMin.getValue(),
                        (Integer) cbMax.getValue(),
                        (Integer) cbStep.getValue());
                case NULL_PAYLOADS -> new NullPayloadsGenerator(
                        (Integer) npCount.getValue(), npIndefinite.isSelected());
                case CHARACTER_FROBBER -> new CharacterFrobberGenerator(
                        parseLines(frobItems.getText()));
                case BIT_FLIPPER -> new BitFlipperGenerator(
                        bfSource.getText(),
                        (BitFlipperGenerator.Format) bfFormat.getSelectedItem());
                case USERNAME_GENERATOR -> new UsernameGeneratorGenerator(
                        parseLines(ugItems.getText()), (Integer) ugCap.getValue());
                case ECB_BLOCK_SHUFFLER -> new EcbBlockShufflerGenerator(
                        ecbInput.getText(),
                        (Integer) ecbBlock.getValue(),
                        (EcbBlockShufflerGenerator.Format) ecbFormat.getSelectedItem(),
                        parseLines(ecbSamples.getText()));
                case COPY_OTHER_PAYLOAD -> new CopyOtherPayloadGenerator(
                        (Integer) copySource.getValue() - 1);
            };
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (RuntimeException e) {
            throw new IllegalArgumentException(
                    selectedType() + " config is invalid: " + e.getMessage(), e);
        }
    }

    private List<String> currentListItems() {
        List<String> items = new ArrayList<>();
        for (int i = 0; i < listModel.size(); i++) {
            items.add(listModel.get(i));
        }
        return items;
    }

    private static Map<Character, Character> parseSubstitutions(String text) {
        Map<Character, Character> map = new LinkedHashMap<>();
        for (String pair : text.split(",")) {
            String trimmed = pair.trim();
            int eq = trimmed.indexOf('=');
            if (eq == 1 && trimmed.length() == 3) {
                map.put(trimmed.charAt(0), trimmed.charAt(2));
            }
        }
        return map;
    }

    private static List<String> parseLines(String text) {
        List<String> lines = new ArrayList<>();
        for (String line : text.split("\n", -1)) {
            if (!line.isEmpty()) {
                lines.add(line);
            }
        }
        return lines;
    }

    // ------------------------------------------------------------------
    // Cards
    // ------------------------------------------------------------------

    private JComponent buildSimpleListCard() {
        JPanel panel = new JPanel(new BorderLayout(6, 6));
        list.setVisibleRowCount(6);
        panel.add(new JScrollPane(list), BorderLayout.CENTER);

        JPanel buttons = new JPanel(new java.awt.GridLayout(0, 1, 0, 4));
        JButton add = new JButton("Add");
        add.addActionListener(e -> {
            String value = addField.getText();
            if (!value.isEmpty()) {
                listModel.addElement(value);
                addField.setText("");
            }
        });
        JButton paste = new JButton("Paste");
        paste.addActionListener(e -> pasteFromClipboard());
        JButton load = new JButton("Load ...");
        load.addActionListener(e -> loadFromFileIntoList());
        JButton remove = new JButton("Remove");
        remove.addActionListener(e -> {
            int[] sel = list.getSelectedIndices();
            // Remove from the end so earlier indices stay valid.
            for (int i = sel.length - 1; i >= 0; i--) {
                listModel.remove(sel[i]);
            }
        });
        JButton clear = new JButton("Clear");
        clear.addActionListener(e -> listModel.clear());
        JButton dedup = new JButton("Deduplicate");
        dedup.addActionListener(e -> deduplicate());

        addField.addActionListener(e -> add.doClick(0));
        buttons.add(paste);
        buttons.add(load);
        buttons.add(remove);
        buttons.add(clear);
        buttons.add(dedup);
        JPanel buttonWrap = new JPanel(new BorderLayout());
        buttonWrap.add(buttons, BorderLayout.NORTH);
        panel.add(buttonWrap, BorderLayout.EAST);

        JPanel addRow = new JPanel(new BorderLayout(4, 0));
        JLabel newItem = new JLabel("New item:");
        newItem.setLabelFor(addField);
        addRow.add(newItem, BorderLayout.WEST);
        addRow.add(addField, BorderLayout.CENTER);
        addRow.add(add, BorderLayout.EAST);
        panel.add(addRow, BorderLayout.SOUTH);
        return panel;
    }

    private JComponent buildRuntimeFileCard() {
        JPanel panel = new JPanel(new BorderLayout(6, 6));
        JPanel row = new JPanel(new BorderLayout(4, 0));
        row.add(new JLabel("File (read at attack time, one per line):"), BorderLayout.NORTH);
        row.add(fileField, BorderLayout.CENTER);
        JButton browse = new JButton("Browse ...");
        browse.addActionListener(e -> {
            JFileChooser chooser = new JFileChooser();
            if (chooser.showOpenDialog(root) == JFileChooser.APPROVE_OPTION) {
                fileField.setText(chooser.getSelectedFile().getAbsolutePath());
            }
        });
        row.add(browse, BorderLayout.EAST);
        panel.add(row, BorderLayout.NORTH);
        return panel;
    }

    private JComponent buildNumbersCard() {
        JPanel panel = new JPanel(new java.awt.GridLayout(0, 2, 6, 4));
        panel.add(new JLabel("Type:"));
        panel.add(numMode);
        panel.add(new JLabel("From:"));
        panel.add(numFrom);
        panel.add(new JLabel("To:"));
        panel.add(numTo);
        panel.add(new JLabel("Step:"));
        panel.add(numStep);
        panel.add(new JLabel("Base:"));
        panel.add(numBase);
        panel.add(new JLabel("Min integer digits:"));
        panel.add(numMinDigits);
        panel.add(new JLabel("Fraction digits (decimal):"));
        panel.add(numFractionDigits);
        return wrapNorth(panel);
    }

    private JComponent buildDatesCard() {
        JPanel panel = new JPanel(new java.awt.GridLayout(0, 2, 6, 4));
        panel.add(new JLabel("From (yyyy-MM-dd):"));
        panel.add(dateFrom);
        panel.add(new JLabel("To (yyyy-MM-dd):"));
        panel.add(dateTo);
        panel.add(new JLabel("Step:"));
        panel.add(dateStep);
        panel.add(new JLabel("Unit:"));
        panel.add(dateUnit);
        panel.add(new JLabel("Format:"));
        panel.add(dateFormat);
        return wrapNorth(panel);
    }

    private JComponent buildBruteCard() {
        JPanel panel = new JPanel(new java.awt.GridLayout(0, 2, 6, 4));
        panel.add(new JLabel("Character set:"));
        panel.add(bruteCharset);
        panel.add(new JLabel("Min length:"));
        panel.add(bruteMin);
        panel.add(new JLabel("Max length:"));
        panel.add(bruteMax);
        return wrapNorth(panel);
    }

    private JComponent buildSubstitutionCard() {
        JPanel panel = new JPanel(new BorderLayout(6, 6));
        JPanel top = new JPanel(new BorderLayout(4, 0));
        top.add(new JLabel("Substitutions (e.g. e=3,a=@):"), BorderLayout.WEST);
        top.add(subRules, BorderLayout.CENTER);
        panel.add(top, BorderLayout.NORTH);
        JPanel center = new JPanel(new BorderLayout(4, 4));
        center.add(new JLabel("Base items (one per line):"), BorderLayout.NORTH);
        center.add(new JScrollPane(subItems), BorderLayout.CENTER);
        panel.add(center, BorderLayout.CENTER);
        return panel;
    }

    private static JComponent wrapNorth(JComponent inner) {
        JPanel wrap = new JPanel(new BorderLayout());
        wrap.add(inner, BorderLayout.NORTH);
        return wrap;
    }

    private static JComponent listCard(String label, JTextArea area) {
        JPanel panel = new JPanel(new BorderLayout(4, 4));
        panel.add(new JLabel(label), BorderLayout.NORTH);
        panel.add(new JScrollPane(area), BorderLayout.CENTER);
        return panel;
    }

    /** Parse a replacement char as a hex code point ("2F", "0x2F") or a literal char. */
    private static int parseCodePoint(String text) {
        String t = text.startsWith("0x") || text.startsWith("0X") ? text.substring(2) : text;
        if (t.length() > 1 && t.chars().allMatch(c -> Character.digit(c, 16) >= 0)) {
            return Integer.parseInt(t, 16);
        }
        return text.isEmpty() ? '/' : text.charAt(0);
    }

    // ------------------------------------------------------------------
    // New-type cards
    // ------------------------------------------------------------------

    private JComponent buildCustomIteratorCard() {
        JPanel rows = new JPanel();
        rows.setLayout(new javax.swing.BoxLayout(rows, javax.swing.BoxLayout.Y_AXIS));
        for (int i = 0; i < CUSTOM_ITERATOR_SLOTS; i++) {
            ciItems[i] = new JTextArea(2, 14);
            ciSeparators[i] = new JTextField(i == 0 ? "" : "-", 4);
            JPanel row = new JPanel(new BorderLayout(4, 0));
            row.setBorder(BorderFactory.createTitledBorder("Position " + (i + 1)));
            row.add(new JScrollPane(ciItems[i]), BorderLayout.CENTER);
            JPanel sep = new JPanel(new BorderLayout(2, 0));
            sep.add(new JLabel("Sep:"), BorderLayout.WEST);
            sep.add(ciSeparators[i], BorderLayout.CENTER);
            row.add(sep, BorderLayout.EAST);
            rows.add(row);
        }
        JScrollPane scroll = new JScrollPane(rows);
        scroll.getVerticalScrollBar().setUnitIncrement(16);
        JPanel panel = new JPanel(new BorderLayout(4, 4));
        panel.add(new JLabel("Up to 8 positions (items one per line); joined with separators:"),
                BorderLayout.NORTH);
        panel.add(scroll, BorderLayout.CENTER);
        return panel;
    }

    private JComponent buildCaseModificationCard() {
        JPanel top = new JPanel(new BorderLayout(4, 0));
        top.add(new JLabel("Case:"), BorderLayout.WEST);
        top.add(caseMode, BorderLayout.CENTER);
        JPanel panel = new JPanel(new BorderLayout(4, 4));
        panel.add(top, BorderLayout.NORTH);
        panel.add(listCard("Items (one per line):", caseItems), BorderLayout.CENTER);
        return panel;
    }

    private JComponent buildIllegalUnicodeCard() {
        JPanel form = new JPanel(new java.awt.GridLayout(0, 2, 6, 4));
        form.add(new JLabel("Match character:"));
        form.add(iuMatch);
        form.add(new JLabel("Replacement (char or hex):"));
        form.add(iuReplacement);
        form.add(new JLabel("Overlong max bytes (2-6):"));
        form.add(iuMaxBytes);
        form.add(iuLowercase);
        form.add(iuPercent);
        JPanel panel = new JPanel(new BorderLayout(4, 4));
        panel.add(form, BorderLayout.NORTH);
        panel.add(listCard("Items (one per line):", iuItems), BorderLayout.CENTER);
        return panel;
    }

    private JComponent buildCharacterBlocksCard() {
        JPanel panel = new JPanel(new java.awt.GridLayout(0, 2, 6, 4));
        panel.add(new JLabel("Base string:"));
        panel.add(cbBase);
        panel.add(new JLabel("Min length:"));
        panel.add(cbMin);
        panel.add(new JLabel("Max length:"));
        panel.add(cbMax);
        panel.add(new JLabel("Step:"));
        panel.add(cbStep);
        return wrapNorth(panel);
    }

    private JComponent buildNullPayloadsCard() {
        JPanel panel = new JPanel(new java.awt.GridLayout(0, 2, 6, 4));
        panel.add(new JLabel("Count:"));
        panel.add(npCount);
        panel.add(new JLabel("Or:"));
        panel.add(npIndefinite);
        return wrapNorth(panel);
    }

    private JComponent buildFrobberCard() {
        return listCard("Base values (one per line); each char position incremented in turn:",
                frobItems);
    }

    private JComponent buildBitFlipperCard() {
        JPanel panel = new JPanel(new java.awt.GridLayout(0, 2, 6, 4));
        panel.add(new JLabel("Source string:"));
        panel.add(bfSource);
        panel.add(new JLabel("Output format:"));
        panel.add(bfFormat);
        return wrapNorth(panel);
    }

    private JComponent buildUsernameCard() {
        JPanel top = new JPanel(new java.awt.GridLayout(0, 2, 6, 4));
        top.add(new JLabel("Max usernames per item:"));
        top.add(ugCap);
        JPanel panel = new JPanel(new BorderLayout(4, 4));
        panel.add(top, BorderLayout.NORTH);
        panel.add(listCard("Names / emails (one per line):", ugItems), BorderLayout.CENTER);
        return panel;
    }

    private JComponent buildEcbCard() {
        JPanel form = new JPanel(new java.awt.GridLayout(0, 2, 6, 4));
        form.add(new JLabel("Input:"));
        form.add(ecbInput);
        form.add(new JLabel("Block size (bytes):"));
        form.add(ecbBlock);
        form.add(new JLabel("Format:"));
        form.add(ecbFormat);
        JPanel panel = new JPanel(new BorderLayout(4, 4));
        panel.add(form, BorderLayout.NORTH);
        panel.add(listCard("Additional encrypted samples (one per line, optional):", ecbSamples),
                BorderLayout.CENTER);
        return panel;
    }

    private JComponent buildCopyOtherCard() {
        JPanel panel = new JPanel(new java.awt.GridLayout(0, 2, 6, 4));
        panel.add(new JLabel("Copy from position (1-based):"));
        panel.add(copySource);
        JLabel note = new JLabel("<html><i>Uses the value at another position (Pitchfork/Cluster bomb).</i></html>");
        panel.add(note);
        return wrapNorth(panel);
    }

    // ------------------------------------------------------------------
    // Simple-list actions
    // ------------------------------------------------------------------

    private void pasteFromClipboard() {
        try {
            Transferable contents = Toolkit.getDefaultToolkit().getSystemClipboard().getContents(null);
            if (contents != null && contents.isDataFlavorSupported(DataFlavor.stringFlavor)) {
                String text = (String) contents.getTransferData(DataFlavor.stringFlavor);
                for (String line : text.split("\r?\n")) {
                    if (!line.isEmpty()) {
                        listModel.addElement(line);
                    }
                }
            }
        } catch (Exception ex) {
            api.logging().logToError("Viper: clipboard paste failed: " + ex.getMessage());
        }
    }

    private void loadFromFileIntoList() {
        JFileChooser chooser = new JFileChooser();
        if (chooser.showOpenDialog(root) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        Path path = chooser.getSelectedFile().toPath();
        new javax.swing.SwingWorker<List<String>,Void>() {
            protected List<String> doInBackground() throws IOException {
                return Files.readAllLines(path,StandardCharsets.UTF_8).stream().filter(line -> !line.isEmpty()).toList();
            }
            protected void done() {
                try {listModel.addAll(get());}
                catch(Exception e){javax.swing.JOptionPane.showMessageDialog(root,"Could not load file: "+e.getMessage());}
            }
        }.execute();
    }

    private void deduplicate() {
        LinkedHashSet<String> unique = new LinkedHashSet<>();
        for (int i = 0; i < listModel.size(); i++) {
            unique.add(listModel.get(i));
        }
        listModel.clear();
        unique.forEach(listModel::addElement);
    }
}
