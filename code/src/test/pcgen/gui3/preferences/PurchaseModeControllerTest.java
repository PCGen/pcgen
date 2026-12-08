/*
 * Copyright 2026 Vest <Vest@users.noreply.github.com>
 *
 * This library is free software; you can redistribute it and/or
 * modify it under the terms of the GNU Lesser General Public
 * License as published by the Free Software Foundation; either
 * version 2.1 of the License, or (at your option) any later version.
 *
 * This library is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the GNU
 * Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public
 * License along with this library; if not, write to the Free Software
 * Foundation, Inc., 59 Temple Place, Suite 330, Boston, MA 02111-1307 USA
 */

package pcgen.gui3.preferences;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.testfx.util.WaitForAsyncUtils.asyncFx;
import static org.testfx.util.WaitForAsyncUtils.waitForFxEvents;

import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import pcgen.core.GameMode;
import pcgen.core.PointBuyCost;
import pcgen.core.PointBuyMethod;
import pcgen.core.SettingsHandler;
import pcgen.system.LanguageBundle;
import pcgen.system.PCGenSettings;

import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Label;
import javafx.scene.control.Spinner;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TablePosition;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javafx.stage.Window;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.testfx.framework.junit5.ApplicationExtension;
import org.testfx.framework.junit5.Start;

/**
 * Drives {@link PurchaseModeController} against a real {@link GameMode} to verify the native
 * JavaFX purchase-mode dialog: the cost table mirrors the mode's point-buy range (score cells
 * read-only, cost cells editable and writing back), the min/max spinners grow/shrink the rows
 * with {@code statMin}/{@code statMax} validation, the method combo surfaces a method's point
 * formula, and OK writes the edits back to the game mode while Cancel leaves it untouched.
 *
 * <p>Runs headless under Monocle like the other gui3 FX tests, so no {@code java.awt.headless}
 * guard is needed. OK really calls {@code CustomData.writePurchaseModeConfiguration()}; the custom
 * data dir is redirected to a {@link TempDir} in {@code setUp} and restored in {@code tearDown}
 * so the write lands in a throwaway location instead of the user's data directory.</p>
 */
@ExtendWith(ApplicationExtension.class)
class PurchaseModeControllerTest
{
	private static final String METHOD_NAME = "TestMethod";
	private static final String METHOD_FORMULA = "25";

	/** Point-buy scores: 8..16, cost == score - 8 (so 0..8). */
	private static final int PURCHASE_MIN = 8;
	private static final int PURCHASE_MAX = 16;
	private static final int STAT_MIN = 3;
	private static final int STAT_MAX = 18;

	/**
	 * A non-linear curve for scores {@value #PURCHASE_MIN}..{@value #PURCHASE_MAX} whose top costs
	 * (5, 8, 12) make a linear extrapolation mis-guess a removed top row: after dropping score 16
	 * (cost 12), the old predictor computed 8 + (8 - 5) = 11, not the authored 12.
	 */
	private static final int[] NON_LINEAR_COSTS = {-4, -2, -1, 0, 1, 3, 5, 8, 12};

	private Stage stage;
	private GameMode previousGame;
	private GameMode gameMode;

	private String previousCustomDir;

	@Start
	void start(Stage window)
	{
		stage = window;
	}

	@BeforeEach
	void setUp(@TempDir Path tempDir)
	{
		// Touch a bundle key so the resource bundle is initialised before FXML loads.
		LanguageBundle.getString("in_Prefs_setCost");

		previousCustomDir = PCGenSettings.getInstance().getProperty(PCGenSettings.CUSTOM_DATA_DIR);
		PCGenSettings.getInstance().setProperty(PCGenSettings.CUSTOM_DATA_DIR, tempDir.toString());

		previousGame = SettingsHandler.getGameAsProperty().get();
		gameMode = buildGameMode();
		SettingsHandler.getGameAsProperty().set(gameMode);
	}

	@AfterEach
	void tearDown() throws Exception
	{
		asyncFx(() -> {
			stage.hide();
			return null;
		}).get(5, TimeUnit.SECONDS);
		SettingsHandler.getGameAsProperty().set(previousGame);
		if (previousCustomDir == null)
		{
			PCGenSettings.getInstance().setProperty(PCGenSettings.CUSTOM_DATA_DIR, "");
		}
		else
		{
			PCGenSettings.getInstance().setProperty(PCGenSettings.CUSTOM_DATA_DIR, previousCustomDir);
		}
	}

	@Test
	void root_should_receiveTheDialogPaddingFromTheStylesheet() throws Exception
	{
		withController(form -> {
			VBox root = form.root();
			root.applyCss();
			assertTrue(root.getStyleClass().containsAll(List.of("character-stats", "purchase-mode")),
					"Root carries both style classes: " + root.getStyleClass());
			assertEquals(new Insets(12), root.getPadding(), "purchase-mode padding applies to the root");
		});
	}

	@Test
	void onNew_should_addTheMethodEnteredInTheDialog() throws Exception
	{
		Form[] loaded = new Form[1];
		withController(form -> loaded[0] = form);
		// onNew blocks in showAndWait, so start it without waiting and drive the dialog separately.
		Platform.runLater(() -> loaded[0].controller().onNew());
		waitForFxEvents();
		asyncFx(() -> {
			DialogPane pane = Window.getWindows().stream()
					.map(window -> window.getScene().getRoot())
					.filter(DialogPane.class::isInstance)
					.map(DialogPane.class::cast)
					.findFirst().orElseThrow();
			((TextField) pane.lookup("#nameEdit")).setText("Heroic");
			((Button) pane.lookupButton(ButtonType.OK)).fire();
		}).get(15, TimeUnit.SECONDS);
		waitForFxEvents();

		boolean added = asyncFx(() -> loaded[0].controller().getMethodComboForTest().getItems().stream()
				.anyMatch(method -> "Heroic".equals(method.getDisplayName()))).get(15, TimeUnit.SECONDS);
		assertTrue(added, "OK in the New Purchase Method dialog must add the method");
	}

	/** Each platform order puts a different button last: Windows ends with Cancel, not OK. */
	@ParameterizedTest
	@ValueSource(strings = {ButtonBar.BUTTON_ORDER_MAC_OS, ButtonBar.BUTTON_ORDER_LINUX,
			ButtonBar.BUTTON_ORDER_WINDOWS})
	void rightColumn_should_alignItsControlsWithTheLastButton(String buttonOrder) throws Exception
	{
		withController(form -> {
			ButtonBar bar = (ButtonBar) form.root().lookup(".button-bar");
			bar.setButtonOrder(buttonOrder);
			stage.sizeToScene();
			form.root().applyCss();
			form.root().layout();
			Node last = bar.lookupAll(".button").stream()
					.max(Comparator.comparingDouble(PurchaseModeControllerTest::rightEdge))
					.orElseThrow();
			double lastRight = rightEdge(last);
			for (String selector : List.of("#minSpinner", "#maxSpinner", ".method-card"))
			{
				assertEquals(lastRight, rightEdge(form.root().lookup(selector)), 0.5,
						selector + " must end where the last button ends");
			}
			Node minSpinner = form.root().lookup("#minSpinner");
			Node minLabel = form.root().lookup(".pm-field-group > .label");
			double bottomGap = form.root().getHeight() - last.localToScene(last.getLayoutBounds()).getMaxY();
			double columnTop = minLabel.localToScene(minLabel.getLayoutBounds()).getMinY();
			double tableGap = minSpinner.localToScene(minSpinner.getLayoutBounds()).getMinX()
					- rightEdge(form.costTable());
			assertEquals(bottomGap, columnTop, 0.5, "Top gap must match the gap below the buttons");
			assertEquals(bottomGap, tableGap, 0.5, "Gap after the table must match the gap below the buttons");
		});
	}

	private static double rightEdge(Node node)
	{
		return node.localToScene(node.getLayoutBounds()).getMaxX();
	}

	@Test
	void costTable_should_haveOneRowPerScoreWithReadOnlyScoreAndEditableCost() throws Exception
	{
		withController(form -> {
			TableView<PurchaseModeController.CostRow> table = form.costTable();
			int expectedRows = (PURCHASE_MAX - PURCHASE_MIN) + 1;
			assertEquals(expectedRows, table.getItems().size(),
					"One row per score from purchaseScoreMin..max");

			for (int i = 0; i < table.getItems().size(); i++)
			{
				assertEquals(PURCHASE_MIN + i, table.getItems().get(i).getScore(),
						"Row scores must run from min to max in order");
			}

			assertFalse(form.scoreColumn().isEditable(), "The score column must be read-only");
			assertTrue(form.costColumn().isEditable(), "The cost column must be editable");
		});
	}

	@Test
	void editingCostCell_should_writeTheNewValueIntoTheRowModel() throws Exception
	{
		withController(form -> {
			TableView<PurchaseModeController.CostRow> table = form.costTable();
			TableColumn<PurchaseModeController.CostRow, Integer> costColumn = form.costColumn();
			PurchaseModeController.CostRow firstRow = table.getItems().get(0);
			int newCost = firstRow.getCost() + 42;

			// Drive the real onEditCommit handler the TextFieldTableCell would fire, so this
			// exercises the controller's commit wiring rather than only the model setter.
			TablePosition<PurchaseModeController.CostRow, Integer> pos = new TablePosition<>(table, 0, costColumn);
			costColumn.getOnEditCommit().handle(
					new TableColumn.CellEditEvent<>(table, pos, TableColumn.editCommitEvent(), newCost));

			assertEquals(newCost, firstRow.getCost(),
					"Committing an edit on the cost cell must write back into the row model");
			assertEquals(newCost, table.getItems().get(0).getCost());
		});
	}

	@Test
	void raisingMaxSpinner_should_addARow() throws Exception
	{
		withController(form -> {
			TableView<PurchaseModeController.CostRow> table = form.costTable();
			int before = table.getItems().size();

			form.maxSpinner().getValueFactory().setValue(PURCHASE_MAX + 1);

			assertEquals(before + 1, table.getItems().size(),
					"Raising the max spinner by one must append a row");
			PurchaseModeController.CostRow added = table.getItems().get(table.getItems().size() - 1);
			assertEquals(PURCHASE_MAX + 1, added.getScore(), "The appended row's score is max + 1");
		});
	}

	@Test
	void loweringMaxSpinner_should_removeTheTopRow() throws Exception
	{
		withController(form -> {
			TableView<PurchaseModeController.CostRow> table = form.costTable();
			int before = table.getItems().size();

			form.maxSpinner().getValueFactory().setValue(PURCHASE_MAX - 1);

			assertEquals(PURCHASE_MAX - 1, form.maxSpinner().getValue().intValue(),
					"The max spinner must accept a one-step decrease (not reverted)");
			assertTrue(form.statusLabel().getText().isEmpty(),
					"A valid decrease must clear the status line (no reject message)");
			assertEquals(before - 1, table.getItems().size(),
					"Lowering the max spinner by one must remove a row");
			PurchaseModeController.CostRow last = table.getItems().get(table.getItems().size() - 1);
			assertEquals(PURCHASE_MAX - 1, last.getScore(),
					"The removed row is the former highest score; the new last row's score is max - 1");
		});
	}

	@Test
	void raisingMaxSpinnerPastStatMax_should_beRejectedWithStatus() throws Exception
	{
		// Pin statMax to the current purchase max so one step up crosses it.
		gameMode.setStatMax(PURCHASE_MAX);
		withController(form -> {
			TableView<PurchaseModeController.CostRow> table = form.costTable();
			int before = table.getItems().size();

			form.maxSpinner().getValueFactory().setValue(PURCHASE_MAX + 1);

			assertEquals(before, table.getItems().size(),
					"A rejected increase must not change the row count");
			assertEquals(PURCHASE_MAX, form.maxSpinner().getValue().intValue(),
					"A rejected increase must revert the spinner");
			assertEquals(LanguageBundle.getFormattedString("in_Prefs_mayNotInc", PURCHASE_MAX),
					form.statusLabel().getText(), "The reject message must be shown");
		});
	}

	@Test
	void selectingMethod_should_populatePointsFieldAndEnableRemove() throws Exception
	{
		withController(form -> {
			ComboBox<PointBuyMethod> combo = form.methodCombo();
			assertFalse(combo.getItems().isEmpty(), "The method combo must list the configured method");

			combo.getSelectionModel().select(0);

			assertEquals(METHOD_FORMULA, form.pointsField().getText(),
					"Selecting a method fills the points field with its point formula");
			assertFalse(form.removeButton().isDisable(), "Selecting a method enables the Remove button");
		});
	}

	@Test
	void onOk_should_writeCostsBackToTheGameMode() throws Exception
	{
		withController(form -> {
			TableView<PurchaseModeController.CostRow> table = form.costTable();
			// Change the cost of the lowest score (index 0) via the model.
			table.getItems().get(0).setCost(99);
			form.controller().onOk(null);
		});

		int[] costs = gameMode.getAbilityScoreCost();
		assertNotNull(costs, "keepNewValues must repopulate the point-buy cost table");
		assertEquals((PURCHASE_MAX - PURCHASE_MIN) + 1, costs.length);
		assertEquals(99, costs[0], "OK must persist the edited cost for the lowest score");
	}

	@Test
	void sortingTheCostTable_should_notChangeTheSavedCosts() throws Exception
	{
		int[][] authored = new int[1][];
		withController(form -> {
			TableView<PurchaseModeController.CostRow> table = form.costTable();
			authored[0] = table.getItems().stream().mapToInt(PurchaseModeController.CostRow::getCost).toArray();
			TableColumn<PurchaseModeController.CostRow, ?> scoreColumn = table.getColumns().getFirst();
			scoreColumn.setSortType(TableColumn.SortType.DESCENDING);
			table.getSortOrder().setAll(List.of(scoreColumn));
			table.sort();
			assertEquals(PURCHASE_MIN, table.getItems().getFirst().getScore(),
					"The cost table must stay in ascending score order");
			form.controller().onOk(null);
		});

		assertArrayEquals(authored[0], gameMode.getAbilityScoreCost(),
				"Each score must keep its own cost after a sort attempt");
	}

	@Test
	void overridingAMethod_should_notChangeTheGameModeUntilOk() throws Exception
	{
		withController(form -> {
			form.controller().addOrOverrideMethod(METHOD_NAME, 99);
			assertEquals(METHOD_FORMULA, sharedMethod().getPointFormula(),
					"Editing must not touch the game mode's method before OK");

			form.controller().onReset(null);
			assertEquals(METHOD_FORMULA, form.controller().getMethodComboForTest().getItems().stream()
					.filter(method -> METHOD_NAME.equals(method.getDisplayName()))
					.findFirst().orElseThrow().getPointFormula(),
					"Reset reloads the saved points");

			form.controller().addOrOverrideMethod(METHOD_NAME, 99);
			form.controller().onCancel(null);
		});
		assertEquals(METHOD_FORMULA, sharedMethod().getPointFormula(), "Cancel must discard the override");

		withController(form -> {
			form.controller().addOrOverrideMethod(METHOD_NAME, 99);
			form.controller().onOk(null);
		});
		assertEquals("99", sharedMethod().getPointFormula(), "OK must save the override");
	}

	private PointBuyMethod sharedMethod()
	{
		return gameMode.getModeContext().getReferenceContext()
				.silentlyGetConstructedCDOMObject(PointBuyMethod.class, METHOD_NAME);
	}

	@Test
	void crossingMinAndMax_should_restoreTheSpinnerToTheKeptValue() throws Exception
	{
		withController(form -> {
			form.minSpinner().getValueFactory().setValue(PURCHASE_MAX + 1);
			assertEquals(PURCHASE_MIN, form.minSpinner().getValue().intValue(),
					"A minimum above the maximum is refused, so the spinner shows the kept minimum");
			assertEquals(LanguageBundle.getString("in_Prefs_minExceedMax"), form.statusLabel().getText());

			form.maxSpinner().getValueFactory().setValue(PURCHASE_MIN - 1);
			assertEquals(PURCHASE_MAX, form.maxSpinner().getValue().intValue(),
					"A maximum below the minimum is refused, so the spinner shows the kept maximum");
			assertEquals(LanguageBundle.getString("in_Prefs_maxBelowMin"), form.statusLabel().getText());
		});
	}

	@Test
	void onCancel_should_leaveTheGameModeUnchanged() throws Exception
	{
		int[] before = gameMode.getAbilityScoreCost().clone();
		withController(form -> {
			TableView<PurchaseModeController.CostRow> table = form.costTable();
			// Edit the model, then cancel: nothing must be written.
			table.getItems().get(0).setCost(123);
			form.controller().onCancel(null);
		});

		int[] after = gameMode.getAbilityScoreCost();
		assertNotNull(after);
		assertEquals(before.length, after.length, "Cancel must not change the cost-table size");
		for (int i = 0; i < before.length; i++)
		{
			assertEquals(before[i], after[i], "Cancel must not change any stored cost");
		}
	}

	@Test
	void loweringThenRaisingMax_should_restoreOriginalCost() throws Exception
	{
		rebuildGameModeWithCosts(NON_LINEAR_COSTS);

		withController(form -> {
			TableView<PurchaseModeController.CostRow> table = form.costTable();
			int before = table.getItems().size();
			int originalTopCost = NON_LINEAR_COSTS[NON_LINEAR_COSTS.length - 1];

			// Drop the top score (16), then add it back.
			form.maxSpinner().getValueFactory().setValue(PURCHASE_MAX - 1);
			form.maxSpinner().getValueFactory().setValue(PURCHASE_MAX);

			assertEquals(before, table.getItems().size(),
					"After lower-then-raise the row count is back to the original");
			PurchaseModeController.CostRow top = table.getItems().get(table.getItems().size() - 1);
			assertEquals(PURCHASE_MAX, top.getScore(), "The re-added row is the former top score");
			assertEquals(originalTopCost, top.getCost(),
					"Re-adding a removed score must restore its authored cost (12), not a predicted value (11)");
		});
	}

	@Test
	void editedCost_should_surviveMaxRoundTrip() throws Exception
	{
		rebuildGameModeWithCosts(NON_LINEAR_COSTS);

		withController(form -> {
			TableView<PurchaseModeController.CostRow> table = form.costTable();
			TableColumn<PurchaseModeController.CostRow, Integer> costColumn = form.costColumn();
			int topIndex = table.getItems().size() - 1;
			int editedCost = 20;

			// Commit an edit on the top row via the real onEditCommit handler (which updates
			// knownCosts), then round-trip the max spinner down and back up.
			TablePosition<PurchaseModeController.CostRow, Integer> pos =
					new TablePosition<>(table, topIndex, costColumn);
			costColumn.getOnEditCommit().handle(
					new TableColumn.CellEditEvent<>(table, pos, TableColumn.editCommitEvent(), editedCost));

			form.maxSpinner().getValueFactory().setValue(PURCHASE_MAX - 1);
			form.maxSpinner().getValueFactory().setValue(PURCHASE_MAX);

			PurchaseModeController.CostRow top = table.getItems().get(table.getItems().size() - 1);
			assertEquals(PURCHASE_MAX, top.getScore(), "The re-added row is the former top score");
			assertEquals(editedCost, top.getCost(),
					"An edited cost must survive a lower-then-raise round trip of the max spinner");
		});
	}

	@Test
	void extendingMaxPastData_should_inheritPreviousScoreCost() throws Exception
	{
		rebuildGameModeWithCosts(NON_LINEAR_COSTS);

		withController(form -> {
			TableView<PurchaseModeController.CostRow> table = form.costTable();
			int highestAuthoredCost = NON_LINEAR_COSTS[NON_LINEAR_COSTS.length - 1];

			// Score PURCHASE_MAX + 1 was never authored: it inherits the previous score's cost,
			// matching GameMode.getAbilityScoreCost()'s carry-forward hole-fill rule.
			form.maxSpinner().getValueFactory().setValue(PURCHASE_MAX + 1);

			PurchaseModeController.CostRow added = table.getItems().get(table.getItems().size() - 1);
			assertEquals(PURCHASE_MAX + 1, added.getScore(), "The appended row's score is max + 1");
			assertEquals(highestAuthoredCost, added.getCost(),
					"A score beyond the authored data inherits the previous (highest authored) score's cost");
		});
	}

	@Test
	void loweringMinSpinner_should_prependARowAndPreserveExistingCosts() throws Exception
	{
		// A non-linear curve so a wipe-to-ramp (resetAllCosts renumbering 0,1,2,...) would be
		// detectable: here cost != row index for the interesting rows.
		int[] nonLinearCosts = {-4, -2, -1, 0, 2, 5, 9, 14, 20};
		rebuildGameModeWithCosts(nonLinearCosts);

		withController(form -> {
			TableView<PurchaseModeController.CostRow> table = form.costTable();
			int before = table.getItems().size();

			form.minSpinner().getValueFactory().setValue(PURCHASE_MIN - 1);

			assertEquals(PURCHASE_MIN - 1, form.minSpinner().getValue().intValue(),
					"The min spinner must accept a one-step decrease (not reverted)");
			assertEquals(before + 1, table.getItems().size(),
					"Lowering the min spinner by one must prepend a row");
			assertEquals(PURCHASE_MIN - 1, table.getItems().get(0).getScore(),
					"The prepended row's score is min - 1");

			// The bug: updatePurchaseScoreMin used to call resetAllCosts(), renumbering every
			// row to 0,1,2,... and wiping the real curve. The existing rows (now shifted by one)
			// must retain their original non-linear costs.
			for (int i = 0; i < nonLinearCosts.length; i++)
			{
				PurchaseModeController.CostRow row = table.getItems().get(i + 1);
				assertEquals(PURCHASE_MIN + i, row.getScore(),
						"Existing rows keep their scores, shifted one position down");
				assertEquals(nonLinearCosts[i], row.getCost(),
						"Lowering the min must not renumber existing rows' costs");
			}
		});
	}

	@Test
	void removingAnOverriddenStandardRestoresTheStandardInDropdown() throws Exception
	{
		withController(form -> {
			form.controller().setStandardFormulasForTest(Map.of("standard fantasy", "15"));
			PointBuyMethod override = new PointBuyMethod();
			override.setName("Standard Fantasy");
			override.setPointFormula("99");
			form.controller().getMethodComboForTest().getItems().setAll(override);
			form.controller().getMethodComboForTest().getSelectionModel().select(override);

			// Use the button, as the user does: a disabled button would not remove anything.
			Button remove = form.controller().getRemoveButtonForTest();
			assertFalse(remove.isDisabled(), "An override of a standard method can be removed");
			remove.fire();

			var items = form.controller().getMethodComboForTest().getItems();
			String formula = items.isEmpty() ? null : items.get(0).getPointFormula();
			assertEquals("15", formula,
				"standard version (bundled formula) must replace the removed override");
		});
	}

	@Test
	void removeButtonDisabledForSelectedStandardMethod() throws Exception
	{
		withController(form -> {
			form.controller().setStandardFormulasForTest(Map.of("low fantasy", "10"));
			PointBuyMethod standard = new PointBuyMethod();
			standard.setName("Low Fantasy");
			standard.setPointFormula("10");
			form.controller().getMethodComboForTest().getItems().setAll(standard);
			form.controller().getMethodComboForTest().getSelectionModel().select(standard);

			assertTrue(form.controller().getRemoveButtonForTest().isDisabled(),
				"Remove must be disabled when a standard method is selected");
		});
	}

	@Test
	void removeButtonEnabledForSelectedCustomMethod() throws Exception
	{
		withController(form -> {
			form.controller().setStandardFormulasForTest(Map.of("low fantasy", "10"));
			PointBuyMethod custom = new PointBuyMethod();
			custom.setName("Vest");
			form.controller().getMethodComboForTest().getItems().setAll(custom);
			form.controller().getMethodComboForTest().getSelectionModel().select(custom);

			assertFalse(form.controller().getRemoveButtonForTest().isDisabled(),
				"Remove must be enabled when a custom method is selected");
		});
	}

	@Test
	void standardMethodIsProtectedAndCustomIsNot() throws Exception
	{
		withController(form -> {
			form.controller().setStandardFormulasForTest(
				Map.of("low fantasy", "10", "standard fantasy", "15"));

			PointBuyMethod standard = new PointBuyMethod();
			standard.setName("Low Fantasy");
			standard.setPointFormula("10");
			PointBuyMethod override = new PointBuyMethod();
			override.setName("Standard Fantasy");
			override.setPointFormula("99");
			PointBuyMethod custom = new PointBuyMethod();
			custom.setName("Vest");

			assertTrue(form.controller().isProtected(standard),
				"a standard name with no override is protected");
			assertFalse(form.controller().isProtected(override),
				"a custom override of a standard method is not protected");
			assertFalse(form.controller().isProtected(custom),
				"a pure custom method is not protected");
		});
	}

	@Test
	void savedMethodsCombo_should_beSortedByPointsDescending() throws Exception
	{
		// Replace the shared single-method mode with one carrying several methods whose
		// point formulas are DISTINCT and inserted OUT OF ORDER, so a passing assertion
		// proves sorting happened rather than echoing insertion order. A non-numeric
		// formula ("abc") must sort to the bottom (Integer.MIN_VALUE) without throwing.
		GameMode mode = new GameMode("PurchaseModeControllerTest");
		mode.setStatMin(STAT_MIN);
		mode.setStatMax(STAT_MAX);
		for (int score = PURCHASE_MIN; score <= PURCHASE_MAX; score++)
		{
			PointBuyCost cost = new PointBuyCost();
			cost.setName(Integer.toString(score));
			cost.setBuyCost(score - PURCHASE_MIN);
			mode.addPointBuyStatCost(cost);
		}

		constructMethod(mode, "Low", "10");
		constructMethod(mode, "Epic", "25");
		constructMethod(mode, "Standard", "15");
		constructMethod(mode, "Weird", "abc");

		gameMode = mode;
		SettingsHandler.getGameAsProperty().set(mode);

		withController(form -> {
			ComboBox<PointBuyMethod> combo = form.methodCombo();
			assertEquals(4, combo.getItems().size(), "Every constructed method must be listed");

			int[] points = combo.getItems().stream()
					.mapToInt(method -> parsePoints(method.getPointFormula()))
					.toArray();

			for (int i = 1; i < points.length; i++)
			{
				assertTrue(points[i - 1] >= points[i],
						"Methods must be ordered by point formula descending (non-increasing)");
			}

			assertEquals(25, points[0], "The highest-budget method (Epic, 25) must be first");
			assertEquals("Epic", combo.getItems().get(0).getDisplayName());
			assertEquals("Standard", combo.getItems().get(1).getDisplayName());
			assertEquals("Low", combo.getItems().get(2).getDisplayName());
			assertEquals("Weird", combo.getItems().get(3).getDisplayName(),
					"A non-numeric formula sorts to the bottom instead of throwing");
		});
	}

	@Test
	void addOrOverrideMethod_addsWhenNameIsNew() throws Exception
	{
		withController(form -> {
			var combo = form.controller().getMethodComboForTest();
			combo.getItems().clear();
			form.controller().addOrOverrideMethod("Vest", 10);

			var items = combo.getItems();
			assertEquals("1|Vest|10",
				items.size() + "|" + items.get(0).getDisplayName() + "|" + items.get(0).getPointFormula(),
				"a brand-new name must be added as a new item");
		});
	}

	@Test
	void addOrOverrideMethod_overridesExistingCaseInsensitively() throws Exception
	{
		withController(form -> {
			var combo = form.controller().getMethodComboForTest();
			combo.getItems().clear();
			PointBuyMethod standard = new PointBuyMethod();
			standard.setName("Standard Fantasy");
			standard.setPointFormula("15");
			combo.getItems().add(standard);
			form.controller().addOrOverrideMethod("standard fantasy", 99); // different case

			var items = combo.getItems();
			assertEquals("1|99", items.size() + "|" + items.get(0).getPointFormula(),
				"override must update in place, not add a second entry");
		});
	}

	@Test
	void addOrOverrideMethod_should_keepTheListSortedAndShowTheMethod() throws Exception
	{
		withController(form -> {
			var combo = form.controller().getMethodComboForTest();
			combo.getItems().setAll(method("High", "20"), method("Low", "10"));

			form.controller().addOrOverrideMethod("Epic", 25);
			assertEquals(List.of("Epic", "High", "Low"), names(combo.getItems()),
					"A new method takes its place by points");
			assertEquals("Epic", combo.getSelectionModel().getSelectedItem().getDisplayName());
			assertEquals("25", form.pointsField().getText(), "Points shows the new method");

			form.controller().addOrOverrideMethod("low", 30);
			assertEquals(List.of("Low", "Epic", "High"), names(combo.getItems()),
					"A changed method moves to its new place");
			assertEquals("Low", combo.getSelectionModel().getSelectedItem().getDisplayName());
			assertEquals("30", form.pointsField().getText(), "Points shows the changed value");
		});
	}

	@Test
	void removingAnOverride_should_putTheRestoredStandardInPointsOrder() throws Exception
	{
		withController(form -> {
			form.controller().setStandardFormulasForTest(Map.of("standard fantasy", "15"));
			var combo = form.controller().getMethodComboForTest();
			PointBuyMethod override = method("Standard Fantasy", "99");
			combo.getItems().setAll(override, method("High", "20"), method("Low", "10"));
			combo.getSelectionModel().select(override);

			form.controller().getRemoveButtonForTest().fire();

			assertEquals(List.of("High", "Standard Fantasy", "Low"), names(combo.getItems()),
					"The restored 15-point standard belongs between 20 and 10");
		});
	}

	private static PointBuyMethod method(String name, String points)
	{
		PointBuyMethod method = new PointBuyMethod();
		method.setName(name);
		method.setPointFormula(points);
		return method;
	}

	private static List<String> names(List<PointBuyMethod> methods)
	{
		return methods.stream().map(PointBuyMethod::getDisplayName).toList();
	}

	private static void constructMethod(GameMode mode, String name, String formula)
	{
		PointBuyMethod method =
				mode.getModeContext().getReferenceContext().constructCDOMObject(PointBuyMethod.class, name);
		method.setPointFormula(formula);
	}

	/** Mirror of the controller's {@code pointsOf}: non-numeric formulas sort lowest. */
	private static int parsePoints(String formula)
	{
		try
		{
			return Integer.parseInt(formula.trim());
		}
		catch (NumberFormatException e)
		{
			return Integer.MIN_VALUE;
		}
	}

	/**
	 * Builds a game mode with a point-buy cost table for scores {@value #PURCHASE_MIN}..
	 * {@value #PURCHASE_MAX} (cost == score - min) and one named purchase method, with
	 * {@code statMin}/{@code statMax} pinned so spinner validation is deterministic.
	 */
	private GameMode buildGameMode()
	{
		GameMode mode = new GameMode("PurchaseModeControllerTest");
		mode.setStatMin(STAT_MIN);
		mode.setStatMax(STAT_MAX);

		for (int score = PURCHASE_MIN; score <= PURCHASE_MAX; score++)
		{
			PointBuyCost cost = new PointBuyCost();
			cost.setName(Integer.toString(score));
			cost.setBuyCost(score - PURCHASE_MIN);
			mode.addPointBuyStatCost(cost);
		}

		PointBuyMethod method =
				mode.getModeContext().getReferenceContext().constructCDOMObject(PointBuyMethod.class, METHOD_NAME);
		method.setPointFormula(METHOD_FORMULA);

		return mode;
	}

	/**
	 * Replaces the active game mode with one whose point-buy costs for scores
	 * {@value #PURCHASE_MIN}..{@value #PURCHASE_MAX} are the supplied values, so a test can assert
	 * against a known non-linear curve. The array length must match the score range.
	 */
	private void rebuildGameModeWithCosts(int[] costs)
	{
		assertEquals((PURCHASE_MAX - PURCHASE_MIN) + 1, costs.length,
				"Cost array must cover every score in the purchase range");

		GameMode mode = new GameMode("PurchaseModeControllerTest");
		mode.setStatMin(STAT_MIN);
		mode.setStatMax(STAT_MAX);

		for (int score = PURCHASE_MIN; score <= PURCHASE_MAX; score++)
		{
			PointBuyCost cost = new PointBuyCost();
			cost.setName(Integer.toString(score));
			cost.setBuyCost(costs[score - PURCHASE_MIN]);
			mode.addPointBuyStatCost(cost);
		}

		PointBuyMethod method =
				mode.getModeContext().getReferenceContext().constructCDOMObject(PointBuyMethod.class, METHOD_NAME);
		method.setPointFormula(METHOD_FORMULA);

		gameMode = mode;
		SettingsHandler.getGameAsProperty().set(mode);
	}

	/**
	 * Loads the real FXML on the FX thread into the shown primary stage (so the OK/Cancel hide
	 * path has a window), then runs the assertions on the FX thread.
	 */
	private void withController(ControllerAssertion assertion) throws Exception
	{
		asyncFx(() -> {
			FXMLLoader loader = new FXMLLoader(
					PurchaseModeController.class.getResource("PurchaseMode.fxml"), LanguageBundle.getBundle());
			Scene scene = loader.load();
			PurchaseModeController controller = loader.getController();
			VBox root = (VBox) scene.getRoot();
			stage.setScene(scene);
			stage.show();
			assertion.check(new Form(controller, root));
			return null;
		}).get(15, TimeUnit.SECONDS);
	}

	@FunctionalInterface
	private interface ControllerAssertion
	{
		void check(Form form) throws Exception;
	}

	/** Exposes the controller and the FXML nodes the assertions read, looked up by fx:id. */
	private record Form(PurchaseModeController controller, VBox root)
	{
		@SuppressWarnings("unchecked")
		TableView<PurchaseModeController.CostRow> costTable()
		{
			return (TableView<PurchaseModeController.CostRow>) root.lookup("#costTable");
		}

		@SuppressWarnings("unchecked")
		TableColumn<PurchaseModeController.CostRow, Integer> scoreColumn()
		{
			return (TableColumn<PurchaseModeController.CostRow, Integer>) costTable().getColumns().get(0);
		}

		@SuppressWarnings("unchecked")
		TableColumn<PurchaseModeController.CostRow, Integer> costColumn()
		{
			return (TableColumn<PurchaseModeController.CostRow, Integer>) costTable().getColumns().get(1);
		}

		@SuppressWarnings("unchecked")
		Spinner<Integer> minSpinner()
		{
			return (Spinner<Integer>) root.lookup("#minSpinner");
		}

		@SuppressWarnings("unchecked")
		Spinner<Integer> maxSpinner()
		{
			return (Spinner<Integer>) root.lookup("#maxSpinner");
		}

		@SuppressWarnings("unchecked")
		ComboBox<PointBuyMethod> methodCombo()
		{
			return (ComboBox<PointBuyMethod>) root.lookup("#methodCombo");
		}

		TextField pointsField()
		{
			return (TextField) root.lookup("#pointsField");
		}

		Button removeButton()
		{
			return (Button) root.lookup("#removeButton");
		}

		Label statusLabel()
		{
			return (Label) root.lookup("#statusLabel");
		}
	}
}
