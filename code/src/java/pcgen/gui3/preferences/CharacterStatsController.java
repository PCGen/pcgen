/*
 * Copyright 2026 Vest <Vest@users.noreply.github.com>
 * Distributed under the GNU Lesser General Public License, version 2.1 or later.
 */

package pcgen.gui3.preferences;

import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.net.URL;
import java.util.Collection;
import java.util.List;

import pcgen.cdom.base.Constants;
import pcgen.cdom.content.RollMethod;
import pcgen.core.GameMode;
import pcgen.core.PointBuyMethod;
import pcgen.core.SettingsHandler;
import pcgen.gui2.prefs.PurchaseModeFrame;
import pcgen.gui3.GuiUtility;
import pcgen.gui3.ResettableController;
import pcgen.gui3.component.OKCloseButtonBar;
import pcgen.system.LanguageBundle;

import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.event.ActionEvent;
import javafx.event.EventHandler;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.RadioButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

import javax.swing.SwingUtilities;

/**
 * Controller for the native JavaFX character stats method dialog. Ports the
 * stat-generation preference logic formerly in the Swing-embedded
 * {@code pcgen.gui2.prefs.CharacterStatsPanel}. See CODE-xxxx.
 */
public final class CharacterStatsController implements ResettableController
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
	@FXML
	private Button purchaseModeButton;
	@FXML
	private VBox buttonBarContainer;

	private RadioButton abilitiesRolledButton;
	private ComboBox<String> abilityRolledModeCombo;

	private String[] pMode;
	private String[] pModeMethodName;
	private PurchaseModeFrame pmsFrame;

	private EventHandler<ActionEvent> rolledModeListener;
	private EventHandler<ActionEvent> purchaseModeListener;
	private EventHandler<ActionEvent> scoreListener;

	private boolean okPressed;

	@FXML
	void initialize()
	{
		URL css = CharacterStatsController.class.getResource("/pcgen/gui2/prefs/CharacterStatsPanel.css");
		if (css != null)
		{
			root.getStylesheets().add(css.toExternalForm());
		}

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

		Collection<PointBuyMethod> methods =
				SettingsHandler.getGameAsProperty().get().getModeContext().getReferenceContext()
			.getConstructedCDOMObjects(PointBuyMethod.class);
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

		buttonBarContainer.getChildren().add(new OKCloseButtonBar(this::onOk, this::onCancel));

		reset();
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
				if (!abilitiesPurchasedButton.isVisible() || (pMode.length == 0))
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
					GuiUtility.runOnJavaFXThreadNow(() ->
					{
						abilityRolledModeCombo.getSelectionModel().select(gameMode.getRollMethodExpressionName());
						return true;
					});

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
		final int finalAllStatsValue = allStatsValue;
		Platform.runLater(() -> abilityScoreCombo.getSelectionModel().select(finalAllStatsValue - gameMode.getStatMin()));

		if ((pMode != null) && (pModeMethodName != null))
		{
			final String methodName = gameMode.getPurchaseModeMethodName();

			for (int i = 0; i < pMode.length; ++i)
			{
				if (pModeMethodName[i].equals(methodName))
				{
					final int iFinal = i;
					GuiUtility.runOnJavaFXThreadNow(() ->
					{
						abilityPurchaseModeCombo.getSelectionModel().select(iFinal);
						return true;
					});
				}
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
	 * Create and display purchase mode stats popup frame.
	 */
	@FXML
	void onPurchaseModeConfig(ActionEvent actionEvent)
	{
		SwingUtilities.invokeLater(this::showPurchaseModeConfiguration);
	}

	private void showPurchaseModeConfiguration()
	{
		if (pmsFrame == null)
		{
			pmsFrame = new PurchaseModeFrame();
			final GameMode gameMode = SettingsHandler.getGameAsProperty().get();

			pmsFrame.setStatMin(gameMode.getStatMin());
			pmsFrame.setStatMax(gameMode.getStatMax());

			// add a listener to know when the window has closed
			pmsFrame.addWindowListener(new WindowAdapter()
			{
				@Override
				public void windowClosed(WindowEvent e)
				{
					Collection<PointBuyMethod> methods = SettingsHandler.getGameAsProperty().get().getModeContext()
						.getReferenceContext().getConstructedCDOMObjects(PointBuyMethod.class);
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

					// free resources
					pmsFrame = null;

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
			});
		}

		pmsFrame.pack();
		pmsFrame.setLocationRelativeTo(null);
		pmsFrame.setVisible(true);
		scoreListener = evt -> abilitiesAllSameButton.setSelected(true);
		purchaseModeListener = evt -> abilitiesPurchasedButton.setSelected(true);
		rolledModeListener = evt -> abilitiesRolledButton.setSelected(true);
		startListeners();

	}

	@FXML
	void onOk(ActionEvent actionEvent)
	{
		okPressed = true;
		apply();
		hideWindow();
	}

	@FXML
	void onCancel(ActionEvent actionEvent)
	{
		hideWindow();
	}

	public boolean isOkPressed()
	{
		return okPressed;
	}

	private void hideWindow()
	{
		root.getScene().getWindow().hide();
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
