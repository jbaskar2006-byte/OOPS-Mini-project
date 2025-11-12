package App;

	import javax.swing.*;
	import javax.swing.event.*;
	import javax.swing.table.*;
	import java.awt.*;
	import java.awt.event.*;
	import java.io.*;
	import java.nio.file.*;
	import java.util.*;
	import java.util.List;
	import java.util.stream.Collectors;

	/**
	 * TagFileOrganizer.java
	 *
	 * Single-file Java Swing application that keeps a simple library of files with tags.
	 * Persisted via Java serialization to "tagfile_organizer.dat" in user.home directory.
	 *
	 * Features:
	 *  - Add files
	 *  - Assign / remove tags
	 *  - Filter by tag or search text
	 *  - Move files to a folder grouped by tag
	 *  - Save/load metadata automatically
	 *
	 * Compile:
	 *   javac TagFileOrganizer.java
	 * Run:
	 *   java TagFileOrganizer
	 */
	public class TagFileOrganizer extends JFrame {
	    // Persistence file
	    private static final Path STORE = Paths.get(System.getProperty("user.home"), ".tagfile_organizer.dat");

	    // Model: path -> metadata
	    private final Map<String, FileMeta> library = new HashMap<>();

	    // Swing models
	    private final DefaultListModel<String> tagListModel = new DefaultListModel<>();
	    private final JTable fileTable;
	    private final FileTableModel fileTableModel = new FileTableModel();
	    private final JTextField searchField = new JTextField();
	    private final DefaultListModel<String> selectedFileTagsModel = new DefaultListModel<>();

	    public TagFileOrganizer() {
	        super("Tag File Organizer");
	        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
	        setSize(900, 600);
	        setLocationRelativeTo(null);

	        // Load store if exists
	        loadStore();

	        // Left: tag list and actions
	        JList<String> tagList = new JList<>(tagListModel);
	        tagList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
	        JScrollPane tagScroll = new JScrollPane(tagList);
	        tagScroll.setBorder(BorderFactory.createTitledBorder("Tags"));

	        JButton addTagBtn = new JButton("New Tag");
	        JButton renameTagBtn = new JButton("Rename Tag");
	        JButton deleteTagBtn = new JButton("Delete Tag");
	        JPanel tagButtons = new JPanel(new GridLayout(1, 3, 5, 5));
	        tagButtons.add(addTagBtn);
	        tagButtons.add(renameTagBtn);
	        tagButtons.add(deleteTagBtn);

	        JPanel leftPanel = new JPanel(new BorderLayout(6, 6));
	        leftPanel.add(tagScroll, BorderLayout.CENTER);
	        leftPanel.add(tagButtons, BorderLayout.SOUTH);

	        // Center: files table + toolbar
	        fileTable = new JTable(fileTableModel);
	        fileTable.setSelectionMode(ListSelectionModel.MULTIPLE_INTERVAL_SELECTION);
	        fileTable.setAutoCreateRowSorter(true);
	        JScrollPane tableScroll = new JScrollPane(fileTable);
	        tableScroll.setBorder(BorderFactory.createTitledBorder("Files"));

	        JButton addFileBtn = new JButton("Add File(s)");
	        JButton removeFileBtn = new JButton("Remove From Library");
	        JButton tagSelectedBtn = new JButton("Add Tag to Selected");
	        JButton removeTagFromSelectedBtn = new JButton("Remove Tag from Selected");
	        JButton moveByTagBtn = new JButton("Move Selected → Folder by Tag");

	        JPanel toolbar = new JPanel(new FlowLayout(FlowLayout.LEFT));
	        toolbar.add(addFileBtn);
	        toolbar.add(removeFileBtn);
	        toolbar.add(tagSelectedBtn);
	        toolbar.add(removeTagFromSelectedBtn);
	        toolbar.add(moveByTagBtn);

	        JPanel centerPanel = new JPanel(new BorderLayout(6, 6));
	        centerPanel.add(toolbar, BorderLayout.NORTH);
	        centerPanel.add(tableScroll, BorderLayout.CENTER);

	        // Right: selected file tags and operations
	        JList<String> selectedFileTags = new JList<>(selectedFileTagsModel);
	        JScrollPane selectedTagsScroll = new JScrollPane(selectedFileTags);
	        selectedTagsScroll.setBorder(BorderFactory.createTitledBorder("Tags for Selected File"));

	        JButton editTagsBtn = new JButton("Edit Tags (single file)");
	        JButton exportBtn = new JButton("Export Library");
	        JButton importBtn = new JButton("Import Library");

	        JPanel rightPanel = new JPanel(new BorderLayout(6,6));
	        rightPanel.add(selectedTagsScroll, BorderLayout.CENTER);

	        JPanel rightButtons = new JPanel(new GridLayout(3,1,5,5));
	        rightButtons.add(editTagsBtn);
	        rightButtons.add(exportBtn);
	        rightButtons.add(importBtn);
	        rightPanel.add(rightButtons, BorderLayout.SOUTH);

	        // Top: search
	        JPanel topPanel = new JPanel(new BorderLayout(6,6));
	        topPanel.setBorder(BorderFactory.createEmptyBorder(6,6,6,6));
	        topPanel.add(new JLabel("Search / Filter:"), BorderLayout.WEST);
	        topPanel.add(searchField, BorderLayout.CENTER);

	        // Layout main
	        JSplitPane leftSplit = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, leftPanel, centerPanel);
	        leftSplit.setResizeWeight(0.15);
	        JSplitPane mainSplit = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, leftSplit, rightPanel);
	        mainSplit.setResizeWeight(0.75);

	        add(topPanel, BorderLayout.NORTH);
	        add(mainSplit, BorderLayout.CENTER);

	        // Populate UI models from library
	        rebuildTagList();
	        fileTableModel.setFiles(new ArrayList<>(library.values()));

	        // Listeners and actions
	        addFileBtn.addActionListener(e -> addFiles());
	        removeFileBtn.addActionListener(e -> removeSelectedFiles());
	        tagSelectedBtn.addActionListener(e -> addTagToSelected(fileTable.getSelectedRows()));
	        removeTagFromSelectedBtn.addActionListener(e -> removeTagFromSelected(fileTable.getSelectedRows()));
	        moveByTagBtn.addActionListener(e -> moveSelectedFilesByTag());

	        addTagBtn.addActionListener(e -> createNewTag());
	        renameTagBtn.addActionListener(e -> renameSelectedTag(tagList.getSelectedValue()));
	        deleteTagBtn.addActionListener(e -> deleteSelectedTag(tagList.getSelectedValue()));

	        tagList.addListSelectionListener(e -> {
	            if (!e.getValueIsAdjusting()) {
	                applyTagFilter(tagList.getSelectedValue());
	            }
	        });

	        searchField.getDocument().addDocumentListener(new DocumentListener() {
	            public void insertUpdate(DocumentEvent e) { applySearchAndFilter(tagList.getSelectedValue()); }
	            public void removeUpdate(DocumentEvent e) { applySearchAndFilter(tagList.getSelectedValue()); }
	            public void changedUpdate(DocumentEvent e) { applySearchAndFilter(tagList.getSelectedValue()); }
	        });

	        fileTable.getSelectionModel().addListSelectionListener(e -> updateSelectedFileTags());

	        editTagsBtn.addActionListener(e -> editTagsForSingleSelected());
	        exportBtn.addActionListener(e -> exportLibrary());
	        importBtn.addActionListener(e -> importLibrary());

	        // Save store on close
	        addWindowListener(new WindowAdapter() {
	            @Override
	            public void windowClosing(WindowEvent e) {
	                saveStore();
	            }
	        });
	    }

	    // ----------------------
	    // UI action implementations
	    // ----------------------

	    private void addFiles() {
	        JFileChooser chooser = new JFileChooser();
	        chooser.setMultiSelectionEnabled(true);
	        chooser.setFileSelectionMode(JFileChooser.FILES_ONLY);
	        int res = chooser.showOpenDialog(this);
	        if (res == JFileChooser.APPROVE_OPTION) {
	            File[] files = chooser.getSelectedFiles();
	            new SwingWorker<Void, FileMeta>() {
	                @Override
	                protected Void doInBackground() {
	                    for (File f : files) {
	                        String path = f.getAbsolutePath();
	                        FileMeta meta = library.getOrDefault(path, new FileMeta(path));
	                        // keep existing tags
	                        library.put(path, meta);
	                        publish(meta);
	                    }
	                    return null;
	                }
	                @Override
	                protected void process(List<FileMeta> chunks) {
	                    fileTableModel.setFiles(new ArrayList<>(library.values()));
	                    rebuildTagList();
	                }
	                @Override
	                protected void done() {
	                    saveStore();
	                }
	            }.execute();
	        }
	    }

	    private void removeSelectedFiles() {
	        int[] rows = fileTable.getSelectedRows();
	        if (rows.length == 0) {
	            JOptionPane.showMessageDialog(this, "Select rows to remove.");
	            return;
	        }
	        int confirm = JOptionPane.showConfirmDialog(this, "Remove selected files from library (this does NOT delete the actual files)?", "Confirm", JOptionPane.YES_NO_OPTION);
	        if (confirm != JOptionPane.YES_OPTION) return;

	        // Collect paths to remove
	        List<String> toRemove = new ArrayList<>();
	        for (int r : rows) {
	            int modelRow = fileTable.convertRowIndexToModel(r);
	            FileMeta meta = fileTableModel.getFileAt(modelRow);
	            toRemove.add(meta.path);
	        }
	        for (String p : toRemove) library.remove(p);
	        fileTableModel.setFiles(new ArrayList<>(library.values()));
	        rebuildTagList();
	        saveStore();
	    }

	    private void addTagToSelected(int[] rows) {
	        if (rows.length == 0) { JOptionPane.showMessageDialog(this, "Select rows first."); return; }
	        String tag = JOptionPane.showInputDialog(this, "Tag to add:");
	        if (tag == null || tag.trim().isEmpty()) return;
	        tag = tag.trim();
	        for (int r : rows) {
	            int modelRow = fileTable.convertRowIndexToModel(r);
	            FileMeta meta = fileTableModel.getFileAt(modelRow);
	            meta.tags.add(tag);
	            library.put(meta.path, meta);
	        }
	        fileTableModel.fireTableDataChanged();
	        rebuildTagList();
	        saveStore();
	    }

	    private void removeTagFromSelected(int[] rows) {
	        if (rows.length == 0) { JOptionPane.showMessageDialog(this, "Select rows first."); return; }
	        String tag = JOptionPane.showInputDialog(this, "Tag to remove:");
	        if (tag == null || tag.trim().isEmpty()) return;
	        tag = tag.trim();
	        for (int r : rows) {
	            int modelRow = fileTable.convertRowIndexToModel(r);
	            FileMeta meta = fileTableModel.getFileAt(modelRow);
	            meta.tags.remove(tag);
	        }
	        fileTableModel.fireTableDataChanged();
	        rebuildTagList();
	        saveStore();
	    }

	    private void moveSelectedFilesByTag() {
	        int[] rows = fileTable.getSelectedRows();
	        if (rows.length == 0) { JOptionPane.showMessageDialog(this, "Select rows first."); return; }
	        String tag = JOptionPane.showInputDialog(this, "Move to folder named after which tag?");
	        if (tag == null || tag.trim().isEmpty()) return;
	        tag = tag.trim();

	        JFileChooser chooser = new JFileChooser();
	        chooser.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
	        chooser.setDialogTitle("Select destination parent folder");
	        int res = chooser.showOpenDialog(this);
	        if (res != JFileChooser.APPROVE_OPTION) return;
	        File parent = chooser.getSelectedFile();
	        Path destDir = parent.toPath().resolve(tag);
	        try {
	            Files.createDirectories(destDir);
	        } catch (IOException ex) {
	            JOptionPane.showMessageDialog(this, "Could not create destination directory: " + ex.getMessage());
	            return;
	        }

	        // Move in background
	        new SwingWorker<Void, String>() {
	            @Override
	            protected Void doInBackground() {
	                for (int r : rows) {
	                    int modelRow = fileTable.convertRowIndexToModel(r);
	                    FileMeta meta = fileTableModel.getFileAt(modelRow);
	                    try {
	                        Path src = Paths.get(meta.path);
	                        if (!Files.exists(src)) { publish("MISSING: " + meta.path); continue; }
	                        Path dest = destDir.resolve(src.getFileName());
	                        Files.move(src, dest, StandardCopyOption.REPLACE_EXISTING);
	                        // update metadata path
	                        library.remove(meta.path);
	                        meta.path = dest.toAbsolutePath().toString();
	                        library.put(meta.path, meta);
	                        publish("Moved: " + dest.toString());
	                    } catch (IOException ex) {
	                        publish("ERROR moving " + meta.path + " : " + ex.getMessage());
	                    }
	                }
	                return null;
	            }
	            @Override
	            protected void process(List<String> chunks) {
	                // show last message
	                String last = chunks.get(chunks.size()-1);
	                System.out.println(last);
	            }
	            @Override
	            protected void done() {
	                fileTableModel.setFiles(new ArrayList<>(library.values()));
	                rebuildTagList();
	                saveStore();
	                JOptionPane.showMessageDialog(TagFileOrganizer.this, "Move operation finished.");
	            }
	        }.execute();
	    }

	    private void createNewTag() {
	        String tag = JOptionPane.showInputDialog(this, "New tag name:");
	        if (tag == null) return;
	        tag = tag.trim();
	        if (tag.isEmpty()) return;
	        if (!tagListModel.contains(tag)) tagListModel.addElement(tag);
	        saveStore();
	    }

	    private void renameSelectedTag(String oldTag) {
	        if (oldTag == null) { JOptionPane.showMessageDialog(this, "Select a tag to rename."); return; }
	        String newTag = JOptionPane.showInputDialog(this, "Rename tag:", oldTag);
	        if (newTag == null) return;
	        newTag = newTag.trim();
	        if (newTag.isEmpty()) return;
	        // rename in all metadata
	        for (FileMeta m : library.values()) {
	            if (m.tags.remove(oldTag)) m.tags.add(newTag);
	        }
	        rebuildTagList();
	        fileTableModel.fireTableDataChanged();
	        saveStore();
	    }

	    private void deleteSelectedTag(String tag) {
	        if (tag == null) { JOptionPane.showMessageDialog(this, "Select a tag to delete."); return; }
	        int conf = JOptionPane.showConfirmDialog(this, "Delete tag '" + tag + "' from library?", "Confirm", JOptionPane.YES_NO_OPTION);
	        if (conf != JOptionPane.YES_OPTION) return;
	        for (FileMeta m : library.values()) m.tags.remove(tag);
	        rebuildTagList();
	        fileTableModel.fireTableDataChanged();
	        saveStore();
	    }

	    private void applyTagFilter(String tag) {
	        applySearchAndFilter(tag);
	    }

	    private void applySearchAndFilter(String tag) {
	        String s = searchField.getText().trim().toLowerCase();
	        List<FileMeta> filtered = library.values().stream()
	                .filter(m -> {
	                    boolean tagOK = (tag == null) || tag.isEmpty() || m.tags.contains(tag);
	                    boolean searchOK = s.isEmpty() ||
	                            m.path.toLowerCase().contains(s) ||
	                            m.tags.stream().anyMatch(t -> t.toLowerCase().contains(s));
	                    return tagOK && searchOK;
	                })
	                .collect(Collectors.toList());
	        fileTableModel.setFiles(filtered);
	    }

	    private void updateSelectedFileTags() {
	        selectedFileTagsModel.clear();
	        int sel = fileTable.getSelectedRow();
	        if (sel == -1) return;
	        int modelRow = fileTable.convertRowIndexToModel(sel);
	        FileMeta meta = fileTableModel.getFileAt(modelRow);
	        meta.tags.forEach(selectedFileTagsModel::addElement);
	    }

	    private void editTagsForSingleSelected() {
	        int sel = fileTable.getSelectedRow();
	        if (sel == -1) { JOptionPane.showMessageDialog(this, "Select a single file to edit tags."); return; }
	        int modelRow = fileTable.convertRowIndexToModel(sel);
	        FileMeta meta = fileTableModel.getFileAt(modelRow);
	        String existing = String.join(", ", meta.tags);
	        String input = JOptionPane.showInputDialog(this, "Edit tags (comma-separated):", existing);
	        if (input == null) return;
	        Set<String> newTags = Arrays.stream(input.split(","))
	                .map(String::trim)
	                .filter(t -> !t.isEmpty())
	                .collect(Collectors.toCollection(LinkedHashSet::new));
	        meta.tags.clear();
	        meta.tags.addAll(newTags);
	        fileTableModel.fireTableRowsUpdated(modelRow, modelRow);
	        rebuildTagList();
	        saveStore();
	    }

	    private void exportLibrary() {
	        JFileChooser chooser = new JFileChooser();
	        chooser.setDialogTitle("Export library file (binary serialized)");
	        chooser.setSelectedFile(new File("tagfile_organizer_export.dat"));
	        if (chooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) return;
	        File out = chooser.getSelectedFile();
	        try (ObjectOutputStream oos = new ObjectOutputStream(new FileOutputStream(out))) {
	            oos.writeObject(library);
	            JOptionPane.showMessageDialog(this, "Exported to: " + out.getAbsolutePath());
	        } catch (IOException ex) {
	            JOptionPane.showMessageDialog(this, "Error exporting: " + ex.getMessage());
	        }
	    }

	    @SuppressWarnings("unchecked")
	    private void importLibrary() {
	        JFileChooser chooser = new JFileChooser();
	        chooser.setDialogTitle("Import library file (binary serialized)");
	        if (chooser.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) return;
	        File in = chooser.getSelectedFile();
	        try (ObjectInputStream ois = new ObjectInputStream(new FileInputStream(in))) {
	            Object obj = ois.readObject();
	            if (obj instanceof Map) {
	                Map<String, FileMeta> imported = (Map<String, FileMeta>) obj;
	                // merge: keep existing tags, add new files
	                for (Map.Entry<String, FileMeta> e : imported.entrySet()) {
	                    FileMeta m = e.getValue();
	                    library.put(e.getKey(), m);
	                }
	                fileTableModel.setFiles(new ArrayList<>(library.values()));
	                rebuildTagList();
	                saveStore();
	                JOptionPane.showMessageDialog(this, "Import successful.");
	            } else {
	                JOptionPane.showMessageDialog(this, "Invalid import file.");
	            }
	        } catch (Exception ex) {
	            JOptionPane.showMessageDialog(this, "Error importing: " + ex.getMessage());
	        }
	    }

	    // ----------------------
	    // Persistence
	    // ----------------------
	    @SuppressWarnings("unchecked")
	    private void loadStore() {
	        if (Files.exists(STORE)) {
	            try (ObjectInputStream ois = new ObjectInputStream(Files.newInputStream(STORE))) {
	                Object obj = ois.readObject();
	                if (obj instanceof Map) {
	                    Map<String, FileMeta> m = (Map<String, FileMeta>) obj;
	                    library.putAll(m);
	                }
	            } catch (Exception ex) {
	                System.err.println("Could not load store: " + ex.getMessage());
	            }
	        }
	    }

	    private void saveStore() {
	        try (ObjectOutputStream oos = new ObjectOutputStream(Files.newOutputStream(STORE))) {
	            oos.writeObject(library);
	        } catch (IOException ex) {
	            System.err.println("Error saving store: " + ex.getMessage());
	        }
	    }

	    // ----------------------
	    // Helpers
	    // ----------------------
	    private void rebuildTagList() {
	        Set<String> tags = new TreeSet<>();
	        for (FileMeta m : library.values()) tags.addAll(m.tags);
	        SwingUtilities.invokeLater(() -> {
	            tagListModel.clear();
	            tags.forEach(tagListModel::addElement);
	        });
	    }

	    // ----------------------
	    // Entry point
	    // ----------------------
	    public static void main(String[] args) {
	        SwingUtilities.invokeLater(() -> {
	            TagFileOrganizer app = new TagFileOrganizer();
	            app.setVisible(true);
	        });
	    }

	    // ----------------------
	    // FileMeta and table model
	    // ----------------------
	    private static class FileMeta implements Serializable {
	        private static final long serialVersionUID = 1L;
	        String path;
	        Set<String> tags = new LinkedHashSet<>();
	        long addedAt = System.currentTimeMillis();

	        FileMeta(String path) {
	            this.path = path;
	        }
	    }

	    private class FileTableModel extends AbstractTableModel {
	        private final String[] cols = {"Path", "Tags", "Size (bytes)", "Added"};
	        private List<FileMeta> files = new ArrayList<>();

	        void setFiles(List<FileMeta> f) {
	            this.files = new ArrayList<>(f);
	            fireTableDataChanged();
	        }

	        FileMeta getFileAt(int row) {
	            return files.get(row);
	        }

	        @Override
	        public int getRowCount() {
	            return files.size();
	        }

	        @Override
	        public int getColumnCount() {
	            return cols.length;
	        }

	        @Override
	        public String getColumnName(int column) {
	            return cols[column];
	        }

	        @Override
	        public Object getValueAt(int rowIndex, int columnIndex) {
	            FileMeta m = files.get(rowIndex);
	            switch (columnIndex) {
	                case 0: return m.path;
	                case 1: return String.join(", ", m.tags);
	                case 2:
	                    try { return Files.size(Paths.get(m.path)); }
	                    catch (Exception ex) { return "N/A"; }
	                case 3: return new Date(m.addedAt).toString();
	            }
	            return "";
	        }
	    }
	}

