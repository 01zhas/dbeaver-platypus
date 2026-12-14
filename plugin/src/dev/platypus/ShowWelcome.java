package dev.platypus;

import org.eclipse.core.commands.AbstractHandler;
import org.eclipse.core.commands.ExecutionEvent;
import org.eclipse.ui.PlatformUI;

/** Help > Platypus Welcome. */
public final class ShowWelcome extends AbstractHandler {
    @Override
    public Object execute(ExecutionEvent event) {
        WelcomeDialog.show(PlatformUI.getWorkbench().getDisplay().getActiveShell());
        return null;
    }
}
