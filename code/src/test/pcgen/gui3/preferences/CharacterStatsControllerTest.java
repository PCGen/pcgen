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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.testfx.util.WaitForAsyncUtils.asyncFx;

import java.util.List;
import java.util.concurrent.TimeUnit;

import pcgen.cdom.base.Constants;
import pcgen.cdom.content.RollMethod;
import pcgen.core.GameMode;
import pcgen.core.PointBuyCost;
import pcgen.core.PointBuyMethod;
import pcgen.core.SettingsHandler;
import pcgen.system.LanguageBundle;

import javafx.fxml.FXMLLoader;
import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.control.ComboBox;
import javafx.scene.control.RadioButton;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.testfx.framework.junit5.ApplicationExtension;
import org.testfx.framework.junit5.Start;

/**
 * Drives {@link CharacterStatsController} against a real {@link GameMode} to verify that
 * {@code reset()} reflects the configured stat-generation method, {@code apply()} writes the
 * chosen method back, the optional "Rolled" card appears only when the mode defines roll methods,
 * and OK/Cancel respect their mutate-or-not contract. Runs headless under Monocle like the other
 * gui3 FX tests, so no {@code java.awt.headless} guard is needed.
 */
@ExtendWith(ApplicationExtension.class)
class CharacterStatsControllerTest
{
	private static final String ROLL_METHOD_NAME = "TestRoll";
	private static final String ROLL_METHOD_EXPR = "4d6";
	private static final String PURCHASE_METHOD_NAME = "TestPurchase";

	private Stage stage;
	private GameMode previousGame;
	private GameMode gameMode;

	@Start
	void start(Stage window)
	{
		stage = window;
	}

	@BeforeEach
	void setUp()
	{
		LanguageBundle.getString("in_Prefs_abilitiesUserRolled");
		previousGame = SettingsHandler.getGameAsProperty().get();
		gameMode = new GameMode("CharacterStatsControllerTest");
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
	}

	@Test
	void reset_should_selectUserRolled() throws Exception
	{
		gameMode.setRollMethod(Constants.CHARACTER_STAT_METHOD_USER);
		gameMode.setAllStatsValue(12);
		withController(form -> {
			assertTrue(form.abilitiesUserRolledButton().isSelected(), "User-rolled radio must be selected");
			assertFalse(form.abilitiesAllSameButton().isSelected());
			assertFalse(form.abilitiesPurchasedButton().isSelected());
			assertEquals("12", form.abilityScoreCombo().getSelectionModel().getSelectedItem(),
					"All-stats combo must reflect the stored value");
		});
	}

	@Test
	void reset_should_selectAllTheSame() throws Exception
	{
		gameMode.setAllStatsValue(15);
		gameMode.setRollMethod(Constants.CHARACTER_STAT_METHOD_ALL_THE_SAME);
		withController(form -> {
			assertTrue(form.abilitiesAllSameButton().isSelected(), "All-the-same radio must be selected");
			assertEquals("15", form.abilityScoreCombo().getSelectionModel().getSelectedItem());
		});
	}

	@Test
	void purchaseCombo_should_listMethodsByPointsDescending() throws Exception
	{
		constructPurchaseMethod();
		constructPurchaseMethod("Low", "10");
		constructPurchaseMethod("Epic", "25");
		constructPurchaseMethod("Odd", "level*2");
		constructPurchaseMethod("Standard", "15");
		gameMode.setPurchaseMethodName("Standard");
		withController(form -> {
			assertEquals(List.of("Epic", "Standard", "Low", PURCHASE_METHOD_NAME, "Odd"),
					form.abilityPurchaseModeCombo().getItems().stream()
							.map(item -> item.split(" ")[0])
							.toList(),
					"Highest points first; a non-numeric formula sorts last");
			assertEquals("Standard (15)", form.abilityPurchaseModeCombo().getSelectionModel().getSelectedItem(),
					"The stored method stays selected after sorting");
		});
		withController(form -> {
			form.abilitiesPurchasedButton().setSelected(true);
			form.abilityPurchaseModeCombo().getSelectionModel().select(0);
			form.controller().apply();
		});
		assertEquals("Epic", gameMode.getPurchaseModeMethodName(),
				"The first row must map to the highest-point method");
	}

	private void constructPurchaseMethod(String name, String points)
	{
		PointBuyMethod method = gameMode.getModeContext().getReferenceContext()
				.constructCDOMObject(PointBuyMethod.class, name);
		method.setPointFormula(points);
	}

	@Test
	void reset_should_selectPurchaseAndItsMethod() throws Exception
	{
		constructPurchaseMethod();
		gameMode.setPurchaseMethodName(PURCHASE_METHOD_NAME);
		withController(form -> {
			assertTrue(form.abilitiesPurchasedButton().isSelected(), "Purchase radio must be selected");
			assertEquals(0, form.abilityPurchaseModeCombo().getSelectionModel().getSelectedIndex(),
					"The stored purchase method must be pre-selected");
		});
	}

	@Test
	void reset_should_selectRolledAndItsMethod() throws Exception
	{
		constructRollMethod();
		gameMode.setRollMethodExpressionByName(ROLL_METHOD_NAME);
		assertEquals(Constants.CHARACTER_STAT_METHOD_ROLLED, gameMode.getRollMethod(),
				"Guard: selecting a roll method switches the mode to Rolled");
		withController(form -> {
			RadioButton rolled = form.rolledButton();
			assertNotNull(rolled, "The Rolled card must exist when the mode defines roll methods");
			assertTrue(rolled.isSelected(), "Rolled radio must be selected");
			assertEquals(ROLL_METHOD_NAME, form.rolledModeCombo().getSelectionModel().getSelectedItem(),
					"The stored rolling method must be pre-selected");
		});
	}

	@Test
	void rolledCard_should_beAbsentWithoutRollMethods() throws Exception
	{
		withController(form -> {
			assertNull(form.rolledButton(), "No Rolled card when the mode has no roll methods");
			assertTrue(form.rolledCardContainer().getChildren().isEmpty(),
					"The Rolled container must stay empty");
		});
	}

	@Test
	void rolledCard_should_bePresentWithRollMethods() throws Exception
	{
		constructRollMethod();
		withController(form -> {
			assertNotNull(form.rolledButton(), "The Rolled card must be built when a roll method exists");
			assertFalse(form.rolledCardContainer().getChildren().isEmpty(),
					"The Rolled container must hold the built card");
		});
	}

	@Test
	void apply_should_writeAllTheSameSelection() throws Exception
	{
		gameMode.setRollMethod(Constants.CHARACTER_STAT_METHOD_USER);
		withController(form -> {
			form.abilityScoreCombo().getSelectionModel().select("14");
			form.abilitiesAllSameButton().setSelected(true);
			form.controller().apply();
		});
		assertEquals(Constants.CHARACTER_STAT_METHOD_ALL_THE_SAME, gameMode.getRollMethod());
		assertEquals(14, gameMode.getAllStatsValue(), "apply() must persist the chosen all-stats value");
	}

	@Test
	void apply_should_writePurchaseSelection() throws Exception
	{
		constructPurchaseMethod();
		gameMode.setRollMethod(Constants.CHARACTER_STAT_METHOD_USER);
		withController(form -> {
			form.abilitiesPurchasedButton().setSelected(true);
			form.abilityPurchaseModeCombo().getSelectionModel().select(0);
			form.controller().apply();
		});
		assertEquals(Constants.CHARACTER_STAT_METHOD_PURCHASE, gameMode.getRollMethod());
		assertEquals(PURCHASE_METHOD_NAME, gameMode.getPurchaseModeMethodName(),
				"apply() must persist the chosen purchase method");
	}

	@Test
	void apply_should_writeRolledSelection() throws Exception
	{
		constructRollMethod();
		gameMode.setRollMethod(Constants.CHARACTER_STAT_METHOD_USER);
		withController(form -> {
			form.rolledButton().setSelected(true);
			form.rolledModeCombo().getSelectionModel().select(ROLL_METHOD_NAME);
			form.controller().apply();
		});
		assertEquals(Constants.CHARACTER_STAT_METHOD_ROLLED, gameMode.getRollMethod());
		assertEquals(ROLL_METHOD_NAME, gameMode.getRollMethodExpressionName(),
				"apply() must persist the chosen rolling method name");
		assertEquals(ROLL_METHOD_EXPR, gameMode.getRollMethodExpression(),
				"The resolved rolling method must carry its expression");
	}

	@Test
	void panel_should_notContainItsOwnDialogButtons() throws Exception
	{
		withController(form -> assertTrue(form.root().lookupAll(".button-bar").isEmpty(),
				"The hosting dialog supplies OK/Cancel"));
	}

	@Test
	void root_should_receiveThePaddingFromItsStylesheet() throws Exception
	{
		withController(form -> {
			form.root().applyCss();
			assertEquals(new Insets(12, 16, 12, 16), form.root().getPadding(),
					"CharacterStats.css must be found and applied");
		});
	}

	@Test
	void editingWithoutApply_should_leaveTheGameModeUnchanged() throws Exception
	{
		gameMode.setRollMethod(Constants.CHARACTER_STAT_METHOD_USER);
		gameMode.setAllStatsValue(11);
		withController(form -> {
			// A host Cancel never calls apply(): edits alone must not write through.
			form.abilitiesAllSameButton().setSelected(true);
			form.abilityScoreCombo().getSelectionModel().select("18");
		});
		assertEquals(Constants.CHARACTER_STAT_METHOD_USER, gameMode.getRollMethod(),
				"Edits must not change the stored method before apply()");
		assertEquals(11, gameMode.getAllStatsValue(), "Edits must not change the stored all-stats value");
	}

	/** Builds a named roll method with an expression in the current mode's reference context. */
	private void constructRollMethod()
	{
		RollMethod rollMethod =
				gameMode.getModeContext().getReferenceContext().constructCDOMObject(RollMethod.class, ROLL_METHOD_NAME);
		rollMethod.setMethodRoll(ROLL_METHOD_EXPR);
		rollMethod.setSortKey(ROLL_METHOD_NAME);
	}

	/**
	 * Builds a named purchase method in the current mode's reference context, plus a stat cost so
	 * the mode counts as a valid purchase mode ({@code getPurchaseModeMethodName} returns the name
	 * only when {@code isPurchaseStatMode} holds, which needs at least one point-buy stat cost).
	 */
	private void constructPurchaseMethod()
	{
		PointBuyMethod method = gameMode.getModeContext().getReferenceContext()
				.constructCDOMObject(PointBuyMethod.class, PURCHASE_METHOD_NAME);
		method.setPointFormula("0");
		PointBuyCost cost = new PointBuyCost();
		cost.setName("10");
		cost.setBuyCost(0);
		gameMode.addPointBuyStatCost(cost);
	}

	/**
	 * Loads the real FXML on the FX thread into the shown primary stage (so the OK/Cancel hide
	 * path has a window), then runs the assertions on the FX thread.
	 */
	private void withController(ControllerAssertion assertion) throws Exception
	{
		asyncFx(() -> {
			FXMLLoader loader = new FXMLLoader(
					CharacterStatsController.class.getResource("CharacterStats.fxml"), LanguageBundle.getBundle());
			Scene scene = loader.load();
			CharacterStatsController controller = loader.getController();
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
		void check(Form form);
	}

	/** Exposes the controller and the FXML nodes the assertions read, looked up by fx:id. */
	private record Form(CharacterStatsController controller, VBox root)
	{
		RadioButton abilitiesUserRolledButton()
		{
			return (RadioButton) root.lookup("#abilitiesUserRolledButton");
		}

		RadioButton abilitiesAllSameButton()
		{
			return (RadioButton) root.lookup("#abilitiesAllSameButton");
		}

		RadioButton abilitiesPurchasedButton()
		{
			return (RadioButton) root.lookup("#abilitiesPurchasedButton");
		}

		@SuppressWarnings("unchecked")
		ComboBox<String> abilityScoreCombo()
		{
			return (ComboBox<String>) root.lookup("#abilityScoreCombo");
		}

		@SuppressWarnings("unchecked")
		ComboBox<String> abilityPurchaseModeCombo()
		{
			return (ComboBox<String>) root.lookup("#abilityPurchaseModeCombo");
		}

		VBox rolledCardContainer()
		{
			return (VBox) root.lookup("#rolledCardContainer");
		}

		/** The Rolled radio is built in code, not declared in FXML, so find it by its label text. */
		RadioButton rolledButton()
		{
			String label = LanguageBundle.getString("in_Prefs_rolled");
			return rolledCardContainer().lookupAll(".radio-button").stream()
					.map(RadioButton.class::cast)
					.filter(button -> label.equals(button.getText()))
					.findFirst()
					.orElse(null);
		}

		@SuppressWarnings("unchecked")
		ComboBox<String> rolledModeCombo()
		{
			return (ComboBox<String>) rolledCardContainer().lookup(".combo-box");
		}
	}
}
