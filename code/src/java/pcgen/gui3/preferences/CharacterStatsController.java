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

import java.awt.Component;
import java.io.IOException;
import java.util.Collection;
import java.util.List;

import pcgen.cdom.base.Constants;
import pcgen.cdom.content.RollMethod;
import pcgen.core.GameMode;
import pcgen.core.PointBuyMethod;
import pcgen.core.SettingsHandler;
import pcgen.gui3.GuiUtility;
import pcgen.gui3.ResettableController;
import pcgen.gui3.SwingHostAware;
import pcgen.system.LanguageBundle;
import pcgen.util.Logging;

import javafx.collections.FXCollections;
import javafx.event.ActionEvent;
import javafx.event.EventHandler;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.RadioButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.stage.Stage;

/**
 * Controller for the character stat-generation preference panel. The panel has no
 * buttons of its own: its host dialog calls {@link #apply()} on OK.
 */
public final class CharacterStatsController implements ResettableController, SwingHostAware
{

	@FXML
	private VBox root;
	@FXML
	private Label headingLabel;
	@FXML
	private VBox userRolledCard;
	@FXML
	private VBox allSameCard;
	@FXML
	private VBox purchaseCard;
	@FXML
	private RadioButton abilitiesUserRolledButton;
	@FXML
	private RadioButton abilitiesAllSameButton;
	@FXML
	private RadioButton abilitiesPurchasedButton;
	@FXML
	private ComboBox<String> abilityScoreCombo;
	@FXML
	private ComboBox<String> abilityPurchaseModeCombo;
	@FXML
	private HBox purchaseModeRow;
	@FXML
	private VBox rolledCardContainer;

	// The Swing component embedding this form, set by ConvertedJavaFXPanel (its only host).
	private Component swingHost;

	private RadioButton abilitiesRolledButton;
	private ComboBox<String> abilityRolledModeCombo;

	private String[] pMode;
	private String[] pModeMethodName;

	private EventHandler<ActionEvent> rolledModeListener;
	private EventHandler<ActionEvent> purchaseModeListener;
	private EventHandler<ActionEvent> scoreListener;

	@FXML
	void initialize()
	{
		root.getStylesheets().add(
			CharacterStatsController.class.getResource("CharacterStats.css").toExternalForm());

		final GameMode gameMode = SettingsHandler.getGameAsProperty().get();

		headingLabel.setText(LanguageBundle.getFormattedString(
			"in_Prefs_abilitiesGenLabel", gameMode.getDisplayName())); //$NON-NLS-1$

		ToggleGroup exclusiveGroup1 = new ToggleGroup();
		abilitiesUserRolledButton.setToggleGroup(exclusiveGroup1);
		abilitiesAllSameButton.setToggleGroup(exclusiveGroup1);
		abilitiesPurchasedButton.setToggleGroup(exclusiveGroup1);

		applyOptionCardStyle(userRolledCard, abilitiesUserRolledButton);
		applyOptionCardStyle(allSameCard, abilitiesAllSameButton);
		applyOptionCardStyle(purchaseCard, abilitiesPurchasedButton);

		for (int i = gameMode.getStatMin(); i <= gameMode.getStatMax(); ++i)
		{
			abilityScoreCombo.getItems().add(String.valueOf(i));
		}

		List<RollMethod> rollMethods =
				gameMode.getModeContext().getReferenceContext().getSortkeySortedCDOMObjects(RollMethod.class);
		if (!rollMethods.isEmpty())
		{
			abilitiesRolledButton = new RadioButton(LanguageBundle.getString("in_Prefs_rolled"));
			abilitiesRolledButton.getStyleClass().add("option-choice");
			abilitiesRolledButton.setToggleGroup(exclusiveGroup1);

			abilityRolledModeCombo = new ComboBox<>();

			for (RollMethod rm : rollMethods)
			{
				abilityRolledModeCombo.getItems().add(rm.getDisplayName());
			}

			VBox rolledCard = optionCard(abilitiesRolledButton, indent(abilityRolledModeCombo));
			rolledCardContainer.getChildren().add(rolledCard);
		}

		Collection<PointBuyMethod> methods = PurchaseModeController.sortedByPointsDescending(
				SettingsHandler.getGameAsProperty().get().getModeContext().getReferenceContext()
			.getConstructedCDOMObjects(PointBuyMethod.class));
		final int purchaseMethodCount = methods.size();

		pMode = new String[purchaseMethodCount];
		pModeMethodName = new String[purchaseMethodCount];

		int i = 0;
		for (PointBuyMethod pbm : methods)
		{
			pMode[i] = pbm.getDescription();
			pModeMethodName[i] = pbm.getDisplayName();
			i++;
		}

		abilityPurchaseModeCombo.setItems(FXCollections.observableArrayList(pMode));

		// Hide the purchase choice when there are no methods, but keep its configuration action available.
		if (purchaseMethodCount == 0)
		{
			purchaseModeRow.setVisible(false);
			purchaseModeRow.setManaged(false);
			abilityPurchaseModeCombo.setVisible(false);
			abilitiesPurchasedButton.setVisible(false);
			abilitiesPurchasedButton.setManaged(false);
		}

		scoreListener = evt -> abilitiesAllSameButton.setSelected(true);
		purchaseModeListener = evt -> abilitiesPurchasedButton.setSelected(true);
		rolledModeListener = evt -> abilitiesRolledButton.setSelected(true);

		reset();
	}

	@Override
	public void setSwingHost(Component host)
	{
		swingHost = host;
	}

	@Override
	public void reset()
	{
		stopListeners();

		final GameMode gameMode = SettingsHandler.getGameAsProperty().get();
		boolean bValid = true;
		final int rollMethod = gameMode.getRollMethod();

		switch (rollMethod)
		{
			case Constants.CHARACTER_STAT_METHOD_USER:
				abilitiesUserRolledButton.setSelected(true);

				break;

			case Constants.CHARACTER_STAT_METHOD_ALL_THE_SAME:
				abilitiesAllSameButton.setSelected(true);

				break;

			case Constants.CHARACTER_STAT_METHOD_PURCHASE:
				if (pMode.length == 0)
				{
					bValid = false;
				}
				else
				{
					abilitiesPurchasedButton.setSelected(true);
				}

				break;

			case Constants.CHARACTER_STAT_METHOD_ROLLED:
				if (abilitiesRolledButton == null)
				{
					bValid = false;
				}
				else
				{
					abilitiesRolledButton.setSelected(true);
					abilityRolledModeCombo.getSelectionModel().select(gameMode.getRollMethodExpressionName());
				}

				break;

			default:
				bValid = false;

				break;
		}

		if (!bValid)
		{
			abilitiesUserRolledButton.setSelected(true);
			gameMode.setRollMethod(Constants.CHARACTER_STAT_METHOD_USER);
		}

		int allStatsValue = Math.min(gameMode.getStatMax(), gameMode.getAllStatsValue());
		allStatsValue = Math.max(gameMode.getStatMin(), allStatsValue);
		gameMode.setAllStatsValue(allStatsValue);
		abilityScoreCombo.getSelectionModel().select(allStatsValue - gameMode.getStatMin());

		final String methodName = gameMode.getPurchaseModeMethodName();
		for (int i = 0; i < pMode.length; ++i)
		{
			if (pModeMethodName[i].equals(methodName))
			{
				abilityPurchaseModeCombo.getSelectionModel().select(i);
			}
		}

		startListeners();
	}

	@Override
	public void apply()
	{
		final GameMode gameMode = SettingsHandler.getGameAsProperty().get();
		gameMode.setAllStatsValue(abilityScoreCombo.getSelectionModel().getSelectedIndex() + gameMode.getStatMin());

		if (abilitiesUserRolledButton.isSelected())
		{
			gameMode.setRollMethod(Constants.CHARACTER_STAT_METHOD_USER);
		}
		else if (abilitiesAllSameButton.isSelected())
		{
			gameMode.setRollMethod(Constants.CHARACTER_STAT_METHOD_ALL_THE_SAME);
		}
		else if (abilitiesPurchasedButton.isSelected())
		{
			if (abilityPurchaseModeCombo.isVisible() && (abilityPurchaseModeCombo.getSelectionModel().getSelectedIndex() >= 0))
			{
				gameMode.setPurchaseMethodName(pModeMethodName[abilityPurchaseModeCombo.getSelectionModel().getSelectedIndex()]);
			}
			else
			{
				gameMode.setRollMethod(Constants.CHARACTER_STAT_METHOD_USER);
			}
		}
		else if ((abilitiesRolledButton != null) && (abilitiesRolledButton.isSelected()))
		{
			if (abilityRolledModeCombo.getSelectionModel().getSelectedIndex() >= 0)
			{
				gameMode.setRollMethodExpressionByName(abilityRolledModeCombo.getSelectionModel().getSelectedItem());
			}
			else
			{
				gameMode.setRollMethod(Constants.CHARACTER_STAT_METHOD_USER);
			}
		}
	}

	/**
	 * Open the native purchase mode configuration window as an owned modal FX stage,
	 * then refresh the available purchase methods once it closes.
	 */
	@FXML
	void onPurchaseModeConfig(ActionEvent actionEvent)
	{
		// Both hosts embed this form in a Swing dialog, which FX modality cannot block.
		Runnable restoreHost = GuiUtility.disableWindowOf(swingHost);
		try
		{
			FXMLLoader loader = new FXMLLoader(
				PurchaseModeController.class.getResource("PurchaseMode.fxml"),
				LanguageBundle.getBundle());
			Scene scene = loader.load();
			Stage stage = new Stage();
			stage.setTitle(LanguageBundle.getString("in_Prefs_purModConf")); //$NON-NLS-1$
			stage.initOwner(root.getScene().getWindow());
			stage.initModality(Modality.WINDOW_MODAL);
			stage.setScene(scene);
			stage.setResizable(true);
			stage.sizeToScene();
			// Allow only vertical resizing: once shown, pin the width (min == max)
			// and let the height grow from the FXML root's minHeight floor.
			// Measured in onShown because the decoration extent is only known
			// once the window is realized.
			stage.setOnShown(e -> {
				stage.setMinWidth(stage.getWidth());
				stage.setMaxWidth(stage.getWidth());
				if (scene.getRoot() instanceof Region sceneRoot)
				{
					double verticalDecoration = stage.getHeight() - scene.getHeight();
					stage.setMinHeight(sceneRoot.minHeight(-1) + verticalDecoration);
				}
			});
			stage.showAndWait();
			refreshPurchaseMethodsAfterConfig();
		}
		catch (IOException e)
		{
			Logging.errorPrint("Failed to load PurchaseMode.fxml", e); //$NON-NLS-1$
		}
		finally
		{
			restoreHost.run();
		}
	}

	/**
	 * Rebuild the purchase-method choices and the purchased-method visibility after the
	 * purchase mode configuration window closes, falling back to User Rolled if the
	 * previously selected purchased method is no longer available.
	 */
	private void refreshPurchaseMethodsAfterConfig()
	{
		Collection<PointBuyMethod> methods = PurchaseModeController.sortedByPointsDescending(
			SettingsHandler.getGameAsProperty().get().getModeContext()
			.getReferenceContext().getConstructedCDOMObjects(PointBuyMethod.class));
		final int purchaseMethodCount = methods.size();
		pMode = new String[purchaseMethodCount];
		pModeMethodName = new String[purchaseMethodCount];

		final String methodName = SettingsHandler.getGameAsProperty().get().getPurchaseModeMethodName();
		abilityPurchaseModeCombo.getItems().clear();

		int i = 0;
		for (PointBuyMethod pbm : methods)
		{
			pMode[i] = pbm.getDescription();
			pModeMethodName[i] = pbm.getDisplayName();
			abilityPurchaseModeCombo.getItems().add(pMode[i]);

			if (pModeMethodName[i].equals(methodName))
			{
				abilityPurchaseModeCombo.getSelectionModel().select(i);
			}
			i++;
		}

		//
		// If user has added at least one method, then make the controls visible. Otherwise
		// it is not a valid choice and cannot be selected, so hide it.
		//
		purchaseModeRow.setVisible(purchaseMethodCount != 0);
		purchaseModeRow.setManaged(purchaseMethodCount != 0);
		abilityPurchaseModeCombo.setVisible(purchaseMethodCount != 0);
		abilitiesPurchasedButton.setVisible(purchaseMethodCount != 0);
		abilitiesPurchasedButton.setManaged(purchaseMethodCount != 0);

		//
		// If no longer visible, but was selected, then use 'user rolled' instead
		//
		if (!abilitiesPurchasedButton.isVisible() && abilitiesPurchasedButton.isSelected())
		{
			abilitiesUserRolledButton.setSelected(true);
		}
	}

	/**
	 * Start the listeners that track changing data. These have to
	 * be stopped when updating data programatically to avoid
	 * spurious setting of dirty flags etc.
	 */
	private void startListeners()
	{
		abilityScoreCombo.setOnAction(scoreListener);
		abilityPurchaseModeCombo.setOnAction(purchaseModeListener);
		if (abilityRolledModeCombo != null)
		{
			abilityRolledModeCombo.setOnAction(rolledModeListener);
		}
	}

	/**
	 * Stop the listeners that track changing data. These have to
	 * be stopped when updating data programatically to avoid
	 * spurious setting of dirty flags etc.
	 */
	private void stopListeners()
	{
		abilityScoreCombo.setOnAction(null);
		abilityPurchaseModeCombo.setOnAction(null);
		if (abilityRolledModeCombo != null)
		{
			abilityRolledModeCombo.setOnAction(null);
		}
	}

	/**
	 * Wraps a control in an indented row so it reads as belonging to the radio button
	 * above it. Indentation and spacing come from the {@code option-detail} CSS class.
	 *
	 * @param control the control to indent
	 * @return the wrapping row
	 */
	private static HBox indent(Node control)
	{
		HBox row = new HBox(control);
		row.getStyleClass().add("option-detail");
		return row;
	}

	private static VBox optionCard(RadioButton choice, Node... details)
	{
		VBox card = new VBox(choice);
		card.getStyleClass().add("method-card");
		card.getChildren().addAll(details);
		applyOptionCardStyle(card, choice);
		return card;
	}

	private static void applyOptionCardStyle(VBox card, RadioButton choice)
	{
		choice.selectedProperty().addListener((observable, oldValue, selected) ->
		{
			if (selected)
			{
				card.getStyleClass().add("selected");
			}
			else
			{
				card.getStyleClass().remove("selected");
			}
		});
	}
}
