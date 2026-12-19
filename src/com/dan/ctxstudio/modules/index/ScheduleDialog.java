package com.dan.ctxstudio.modules.index;

import com.dan.ctxstudio.app.Forms;
import com.dan.ctxstudio.dal.CtxSchedulerDao;
import com.dan.ctxstudio.dal.Jdbc;
import com.dan.ctxstudio.icons.FGlyph;
import com.dan.ctxstudio.model.OptimizeMode;
import com.dan.ctxstudio.ui.*;
import java.awt.*;
import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

/** Wartungsjob (Sync oder Optimize) per DBMS_SCHEDULER planen. */
public class ScheduleDialog extends FDialog {

    enum Action { SYNC, OPTIMIZE_FAST, OPTIMIZE_FULL, OPTIMIZE_REBUILD }

    private static final String[][] PRESETS = {
            {"Alle 5 Minuten", "FREQ=MINUTELY;INTERVAL=5"},
            {"Stündlich", "FREQ=HOURLY;INTERVAL=1"},
            {"Täglich 02:00", "FREQ=DAILY;BYHOUR=2;BYMINUTE=0"},
            {"Sonntags 03:00", "FREQ=WEEKLY;BYDAY=SUN;BYHOUR=3;BYMINUTE=0"},
            {"Eigenes Intervall", ""}};

    private final String index;
    private final FComboBox<Action> action = new FComboBox<>(Action.values());
    private final FComboBox<String> preset = new FComboBox<>();
    private final FTextField interval = new FTextField("FREQ=HOURLY;INTERVAL=1", 28);
    private final FTextField maxTime = new FTextField("60", 6);
    private final FTextField jobName = new FTextField("", 28);
    private final FCodeEditor preview = new FCodeEditor();

    public ScheduleDialog(Window owner, String index) {
        super(owner, "Wartungsjob planen – " + index);
        this.index = index;
        setLogo(FGlyph.CLOCK);
        for (String[] p : PRESETS) preset.addItem(p[0]);
        preset.setSelectedIndex(1);
        preset.addActionListener(e -> {
            String v = PRESETS[preset.getSelectedIndex()][1];
            if (!v.isEmpty()) interval.setText(v);
        });
        action.addActionListener(e -> { jobName.setText(defaultName()); update(); });
        jobName.setText(defaultName());
        DocumentListener dl = new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { update(); }
            @Override public void removeUpdate(DocumentEvent e) { update(); }
            @Override public void changedUpdate(DocumentEvent e) { }
        };
        interval.getDocument().addDocumentListener(dl);
        maxTime.getDocument().addDocumentListener(dl);
        jobName.getDocument().addDocumentListener(dl);
        preview.setEditable(false);
        JScrollPane sp = preview.wrap();
        sp.setPreferredSize(new Dimension(540, 150));
        getBody().add(new Forms()
                .add("Aktion", action)
                .add("Zeitplan", preset)
                .add("Repeat-Interval", interval)
                .add("Max. Minuten (FULL)", maxTime)
                .add("Jobname", jobName)
                .caption("Vorschau")
                .full(sp)
                .full(FLabel.dim("Benötigt das Recht CREATE JOB."))
                .panel());
        addOkCancel("Job anlegen");
        update();
    }

    private String defaultName() {
        String a = action.getSelectedItem() == Action.SYNC ? "SYNC" : "OPT";
        String n = CtxSchedulerDao.PREFIX + a + "_" + index;
        return n.length() > 30 ? n.substring(0, 30) : n;
    }

    public String getJobName() { return jobName.getText().trim().toUpperCase(); }

    public String getInterval() { return interval.getText().trim(); }

    public String getPlsqlAction() {
        Action a = (Action) action.getSelectedItem();
        if (a == Action.SYNC) return "BEGIN ctx_ddl.sync_index(" + Jdbc.lit(index) + "); END;";
        OptimizeMode m = a == Action.OPTIMIZE_FAST ? OptimizeMode.FAST : a == Action.OPTIMIZE_FULL ? OptimizeMode.FULL : OptimizeMode.REBUILD;
        String mt = m == OptimizeMode.FULL && !maxTime.getText().trim().isEmpty() ? ", maxtime => " + maxTime.getText().trim() : "";
        return "BEGIN ctx_ddl.optimize_index(" + Jdbc.lit(index) + ", " + Jdbc.lit(m.name()) + mt + "); END;";
    }

    private void update() {
        preview.setText("BEGIN\n  dbms_scheduler.create_job(\n    job_name        => " + Jdbc.lit(getJobName())
                + ",\n    job_type        => 'PLSQL_BLOCK',\n    job_action      => " + Jdbc.lit(getPlsqlAction())
                + ",\n    repeat_interval => " + Jdbc.lit(getInterval()) + ",\n    enabled         => TRUE);\nEND;");
    }
}
