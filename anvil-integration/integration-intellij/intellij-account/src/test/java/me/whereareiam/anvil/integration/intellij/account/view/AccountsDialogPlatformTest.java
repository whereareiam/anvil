package me.whereareiam.anvil.integration.intellij.account.view;

import com.intellij.openapi.ui.Messages;
import com.intellij.openapi.ui.TestDialogManager;
import com.intellij.openapi.util.Disposer;
import com.intellij.openapi.util.io.FileUtil;
import com.intellij.testFramework.TestActionEvent;
import com.intellij.ui.CommonActionsPanel;
import com.intellij.ui.components.JBTabbedPane;
import com.intellij.ui.table.JBTable;
import com.intellij.util.ui.JBUI;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JPanel;

import me.whereareiam.anvil.integration.intellij.AccountPlatformTestCase;
import me.whereareiam.anvil.integration.intellij.SwingTestSupport;
import me.whereareiam.anvil.integration.intellij.account.AccountLibrary;
import me.whereareiam.anvil.integration.intellij.account.settings.AccountSettings;
import me.whereareiam.anvil.integration.intellij.account.view.pool.PoolsPanel;
import me.whereareiam.anvil.integration.intellij.model.source.ScenarioSource;

public class AccountsDialogPlatformTest extends AccountPlatformTestCase {
	public void testProjectAndGlobalAccountsAreListedWithTheirSource() throws Exception {
		var library = AccountLibrary.getInstance(getProject());
		Path project = temporary("project-accounts");
		Path global = temporary("global-accounts");
		library.setDirectory(project);
		library.setIncludesGlobal(true);
		AccountSettings.getInstance().setDirectory(global);
		Files.writeString(project.resolve("alice.json"), account("alice", "Alice"));
		Files.writeString(global.resolve("bob.json"), account("bob", "Bob"));
		library.setIncludesGlobal(false);
		var single = dialog(project);
		SwingTestSupport.await(() -> SwingTestSupport.text(single).contains("1 account available to this project."));
		library.setIncludesGlobal(true);

		var view = dialog(project);
		var table = SwingTestSupport.find(SwingTestSupport.find(view, AccountListPanel.class), JBTable.class);
		SwingTestSupport.await(() -> table.getRowCount() == 2);

		assertEquals("Project", table.getValueAt(0, 2));
		assertEquals("Global", table.getValueAt(1, 2));
		assertTrue(SwingTestSupport.text(view).contains("2 accounts available to this project."));
	}

	public void testEmptyProjectOffersSignInAndImportInTheList() throws Exception {
		SwingTestSupport.useDarcula(getTestRootDisposable());
		var library = AccountLibrary.getInstance(getProject());
		Path directory = temporary("project-account-preview");
		library.setDirectory(directory);
		library.setIncludesGlobal(false);

		var view = dialog(directory);
		var accounts = SwingTestSupport.find(view, AccountListPanel.class);
		var table = SwingTestSupport.find(accounts, JBTable.class);
		SwingTestSupport.await(() -> SwingTestSupport.text(view).contains("0 accounts available"));

		assertEquals("No accounts available to this project", table.getEmptyText().getText());
		String offers = table.getEmptyText().getSecondaryComponent().getCharSequence(false).toString();
		assertTrue(offers, offers.contains("Sign in") && offers.contains("import an account file"));
		assertNotNull(SwingTestSupport.button(view, "Close"));
		assertNull(SwingTestSupport.button(view, "OK"));
		SwingTestSupport.capture(view, "project-accounts-empty", 780, 550);
	}

	public void testPoolsAndAccountsRenderAfterRefresh() throws Exception {
		SwingTestSupport.useDarcula(getTestRootDisposable());
		var library = AccountLibrary.getInstance(getProject());
		Path directory = temporary("project-account-pools");
		library.setDirectory(directory);
		library.setIncludesGlobal(false);
		Files.writeString(directory.resolve("alice.json"), account("alice", "Alice"));
		Files.writeString(directory.resolve("bob.json"), account("bob", "Bob"));
		library.savePool(null, "Test players", List.of("alice", "bob"));

		var view = dialog(directory);
		var table = SwingTestSupport.find(SwingTestSupport.find(view, AccountListPanel.class), JBTable.class);
		SwingTestSupport.await(() -> table.getRowCount() == 2);
		SwingTestSupport.capture(view, "project-accounts-populated", 780, 550);
		SwingTestSupport.find(view, JBTabbedPane.class).setSelectedIndex(1);
		var pools = SwingTestSupport.find(SwingTestSupport.find(view, PoolsPanel.class), JBTable.class);

		assertEquals(1, pools.getRowCount());
		assertEquals("Test players", pools.getValueAt(0, 0));
		assertEquals("alice, bob", pools.getValueAt(0, 1));
		SwingTestSupport.capture(view, "project-accounts-pools", 780, 550);
	}

	public void testProblemsThatWouldStopARunAreShown() throws Exception {
		var library = AccountLibrary.getInstance(getProject());
		Path project = temporary("project-duplicates");
		Path global = temporary("global-duplicates");
		library.setDirectory(project);
		library.setIncludesGlobal(true);
		AccountSettings.getInstance().setDirectory(global);
		Files.writeString(project.resolve("alice.json"), account("alice", "Alice"));
		Files.writeString(global.resolve("alice.json"), account("alice", "Alice"));

		var view = dialog(project);

		SwingTestSupport.await(() -> SwingTestSupport.text(view).contains("Duplicate account ID 'alice'"));
	}

	public void testRemovingAnAccountNamesItsPoolsAndDeletesItsFile() throws Exception {
		var library = AccountLibrary.getInstance(getProject());
		Path directory = temporary("project-account-removal");
		library.setDirectory(directory);
		library.setIncludesGlobal(false);
		Files.writeString(directory.resolve("alice.json"), account("alice", "Alice"));
		library.savePool(null, "Test players", List.of("alice"));

		var view = dialog(directory);
		var questions = answerYes();
		remove(SwingTestSupport.find(view, AccountListPanel.class));

		assertEquals(List.of("Remove project account 'alice'? Its saved sign-in will be deleted."
				+ "\nPool memberships are retained in: Test players"), questions);
		SwingTestSupport.await(() -> SwingTestSupport.text(view).contains("0 accounts available to this project."));
		assertFalse(Files.exists(directory.resolve("alice.json")));
	}

	public void testRemovingAPoolKeepsItsAccounts() throws Exception {
		var library = AccountLibrary.getInstance(getProject());
		Path directory = temporary("project-pool-removal");
		library.setDirectory(directory);
		library.setIncludesGlobal(false);
		Files.writeString(directory.resolve("alice.json"), account("alice", "Alice"));
		library.savePool(null, "Test players", List.of("alice"));

		var view = dialog(directory);
		var questions = answerYes();
		var panel = SwingTestSupport.find(view, PoolsPanel.class);
		remove(panel);

		assertEquals(List.of("Remove pool 'Test players'? Account files will remain available."), questions);
		var pools = SwingTestSupport.find(panel, JBTable.class);
		SwingTestSupport.await(() -> pools.getRowCount() == 0 && pools.isEnabled());
		assertTrue(library.catalog().getPools().isEmpty());
		assertTrue(Files.exists(directory.resolve("alice.json")));
	}

	/**
	 * Removes the first row of a list with its toolbar, once the list has loaded.
	 */
	private void remove(JComponent list) throws Exception {
		var table = SwingTestSupport.find(list, JBTable.class);
		SwingTestSupport.await(() -> table.getRowCount() == 1 && table.isEnabled());
		table.setRowSelectionInterval(0, 0);
		var button = SwingTestSupport.find(list, CommonActionsPanel.class).getAnActionButton(CommonActionsPanel.Buttons.REMOVE);
		button.actionPerformed(TestActionEvent.createTestEvent(button));
	}

	private List<String> answerYes() {
		List<String> questions = new ArrayList<>();
		TestDialogManager.setTestDialog(question -> {
			questions.add(question);
			return Messages.YES;
		}, getTestRootDisposable());

		return questions;
	}

	private JComponent dialog(Path directory) {
		ScenarioSource source = ScenarioSource.builder().id("fixture").displayName("Example").integrationId("gradle")
				.directory(directory).build();
		var dialog = new AccountsDialog(getProject(), source);
		Disposer.register(getTestRootDisposable(), dialog.getDisposable());
		var panel = new JPanel(new BorderLayout(0, 12));
		panel.setBorder(JBUI.Borders.empty(12));
		panel.add(dialog.createCenterPanel(), BorderLayout.CENTER);
		var footer = new JPanel(new FlowLayout(FlowLayout.RIGHT));
		assertEquals(1, dialog.createActions().length);
		footer.add(new JButton(dialog.createActions()[0]));
		panel.add(footer, BorderLayout.SOUTH);
		return panel;
	}

	private Path temporary(String prefix) throws Exception {
		Path path = Files.createTempDirectory(prefix);
		Disposer.register(getTestRootDisposable(), () -> FileUtil.delete(path.toFile()));
		return path;
	}

	private static String account(String id, String user) {
		return "{\"schemaVersion\":1,\"accountId\":\"" + id + "\",\"provider\":\"mcprotocol\",\"username\":\""
				+ user + "\",\"credentials\":{}}";
	}
}
