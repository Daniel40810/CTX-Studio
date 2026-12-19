package com.dan.ctxstudio.modules.index;

import com.dan.ctxstudio.app.Forms;
import com.dan.ctxstudio.icons.FGlyph;
import com.dan.ctxstudio.model.OptimizeMode;
import com.dan.ctxstudio.ui.*;
import java.awt.*;
import javax.swing.*;

/** Parameter für CTX_DDL.OPTIMIZE_INDEX. */
public class OptimizeDialog extends FDialog {

    private final FComboBox<OptimizeMode> mode = new FComboBox<>(OptimizeMode.values());
    private final JLabel info = FLabel.dim(" ");
    private final FTextField maxTime = new FTextField("", 8);
    private final FTextField token = new FTextField("", 16);
    private final FTextField tokenType = new FTextField("0", 6);

    public OptimizeDialog(Window owner, String index) {
        super(owner, "Optimieren – " + index);
        setLogo(FGlyph.OPTIMIZE);
        maxTime.setPlaceholder("Minuten (nur FULL)");
        getBody().add(new Forms()
                .add("Stufe", mode)
                .full(info)
                .add("Max. Laufzeit", maxTime)
                .add("Token", token)
                .add("Token-Typ", tokenType)
                .panel());
        getBody().setPreferredSize(new Dimension(460, 230));
        mode.addActionListener(e -> update());
        mode.setSelectedItem(OptimizeMode.FULL);
        addOkCancel("Optimieren");
        update();
    }

    private void update() {
        OptimizeMode m = getMode();
        info.setText("<html>" + m.description + "</html>");
        maxTime.setEnabled(m == OptimizeMode.FULL);
        token.setEnabled(m == OptimizeMode.TOKEN);
        tokenType.setEnabled(m == OptimizeMode.TOKEN || m == OptimizeMode.TOKEN_TYPE);
    }

    public OptimizeMode getMode() { return (OptimizeMode) mode.getSelectedItem(); }

    public Integer getMaxTime() { return parse(maxTime.getText()); }

    public String getToken() { return token.getText().trim().isEmpty() ? null : token.getText().trim(); }

    public Integer getTokenType() { return parse(tokenType.getText()); }

    private static Integer parse(String s) {
        try {
            return s.trim().isEmpty() ? null : Integer.valueOf(s.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
