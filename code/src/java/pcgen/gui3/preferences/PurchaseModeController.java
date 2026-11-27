/*
 * Copyright 2026 Vest <Vest@users.noreply.github.com>
 * Distributed under the GNU Lesser General Public License, version 2.1 or later.
 */

package pcgen.gui3.preferences;

import java.io.IOException;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import pcgen.core.CustomData;
import pcgen.core.GameMode;
import pcgen.core.Globals;
import pcgen.core.PointBuyCost;
import pcgen.core.PointBuyMethod;
import pcgen.core.PointBuyMethodReader;
import pcgen.core.RuleConstants;
import pcgen.core.SettingsHandler;
import pcgen.gui3.component.OKCloseButtonBar;
import pcgen.gui3.dialog.NewPurchaseMethodDialogController;
import pcgen.rules.context.AbstractReferenceContext;
import pcgen.system.ConfigurationSettings;
import pcgen.system.LanguageBundle;
import pcgen.util.Logging;

import javafx.beans.property.IntegerProperty;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.Spinner;
import javafx.scene.control.SpinnerValueFactory;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.control.cell.TextFieldTableCell;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.util.StringConverter;
import javafx.util.converter.IntegerStringConverter;

/**
 * Controller for the native JavaFX purchase mode (point buy) configuration
 * dialog. Ports the logic of {@code pcgen.gui2.prefs.PurchaseModeFrame}.
 */
public final class PurchaseModeController
{
	private static final int STANDARD_MIN_PURCHASE_SCORE = 8;
	private static final int STANDARD_MAX_PURCHASE_SCORE = 18;

	@FXML
	private VBox root;
	@FXML
	private TableView<CostRow> costTable;
	@FXML
	private TableColumn<CostRow, Integer> scoreColumn;
	@FXML
	private TableColumn<CostRow, Integer> costColumn;
	@FXML
	private Spinner<Integer> minSpinner;
	@FXML
	private Spinner<Integer> maxSpinner;
	@FXML
	private ComboBox<PointBuyMethod> methodCombo;
	@FXML
	private TextField pointsField;
	@FXML
	private Button removeButton;
	@FXML
	private Label statusLabel;
	@FXML
	private VBox buttonBarContainer;

	private int statMin = STANDARD_MIN_PURCHASE_SCORE;
	private int statMax = STANDARD_MAX_PURCHASE_SCORE;

	private final ObservableList<CostRow> currentValues = FXCollections.observableArrayList();

	/**
	 * Authoritative per-score cost (score -&gt; cost). A score's cost is a fixed,
	 * authored property, so this survives rows being hidden or removed by range
	 * changes: re-adding a score restores its real cost instead of guessing one.
	 */
	private final Map<Integer, Integer> knownCosts = new HashMap<>();

	/** Saved snapshot used by Reset. */
	private List<int[]> savedValues = new ArrayList<>();
	private int savedPurchaseScoreMin;
	private int savedPurchaseScoreMax;

	private int currentPurchaseScoreMin = 10;
	private int currentPurchaseScoreMax = 10;

	/**
	 * Guards spinner listeners while updating values programmatically. Safe as a
	 * plain (non-volatile) field because all spinner value changes and FXML
	 * handlers run on the JavaFX application thread only, so there is no
	 * cross-thread visibility concern.
	 */
	private boolean updatingSpinners;

	private boolean okPressed;

	/** Lower-cased display names of bundled standard methods for the current game mode. */
	private Set<String> standardMethodNames = Set.of();

	/** Lower-cased name → bundled point formula for standard methods of the current game mode. */
	private Map<String, String> standardFormulas = Map.of();

	@FXML
	void initialize()
	{
		URL css = PurchaseModeController.class.getResource("/pcgen/gui2/prefs/CharacterStatsPanel.css");
		if (css != null)
		{
			root.getStylesheets().add(css.toExternalForm());
		}

		final GameMode gameMode = SettingsHandler.getGameAsProperty().get();
		statMin = gameMode.getStatMin();
		statMax = gameMode.getStatMax();

		standardFormulas = PointBuyMethodReader.readMethodsByLowerName(
			PointBuyMethodReader.bundledFile(
				ConfigurationSettings.getSystemsDir(), gameMode.getFolderName()));
		standardMethodNames = Set.copyOf(standardFormulas.keySet());

		scoreColumn.setEditable(false);
		scoreColumn.setCellValueFactory(cellData -> new ReadOnlyObjectWrapper<>(cellData.getValue().getScore()));

		costColumn.setEditable(true);
		costColumn.setCellValueFactory(cellData -> cellData.getValue().costProperty().asObject());
		costColumn.setCellFactory(TextFieldTableCell.forTableColumn(new IntegerStringConverter()));
		costColumn.setOnEditCommit(event ->
		{
			Integer newCost = event.getNewValue();
			if (newCost != null)
			{
				event.getRowValue().setCost(newCost);
				knownCosts.put(event.getRowValue().getScore(), newCost);
			}
		});

		costTable.setEditable(true);
		costTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
		costTable.setItems(currentValues);

		// Build the saved snapshot and copy it into the current values.
		initValues();
		copySavedToCurrent();

		configureSpinners();

		initializeCurrentPurchaseMethods();

		Button resetButton = new Button(LanguageBundle.getString("in_Prefs_Reset")); //$NON-NLS-1$
		resetButton.setTooltip(new Tooltip(LanguageBundle.getString("in_Prefs_ResetTip"))); //$NON-NLS-1$
		resetButton.setOnAction(this::onReset);
		ButtonBar.setButtonData(resetButton, ButtonBar.ButtonData.BACK_PREVIOUS);

		OKCloseButtonBar buttonBar = new OKCloseButtonBar(this::onOk, this::onCancel);
		buttonBar.getButtons().add(resetButton);
		buttonBarContainer.getChildren().add(buttonBar);

		statusLabel.setText(LanguageBundle.getString("in_Prefs_setCost")); //$NON-NLS-1$
	}

	/**
	 * Configure the min/max spinners. Each unit step mirrors the old
	 * increase/decrease button handlers of {@code PurchaseModeFrame}.
	 */
	private void configureSpinners()
	{
		// Wide static bounds; validation against statMin/statMax (honoring the
		// ABILRANGE rule) is done in the value listeners below.
		minSpinner.setValueFactory(
			new SpinnerValueFactory.IntegerSpinnerValueFactory(-1000, 1000, currentPurchaseScoreMin, 1));
		maxSpinner.setValueFactory(
			new SpinnerValueFactory.IntegerSpinnerValueFactory(-1000, 1000, currentPurchaseScoreMax, 1));

		minSpinner.valueProperty().addListener((_, _, newVal) ->
		{
			if (updatingSpinners || newVal == null)
			{
				return;
			}
			onMinSpinnerChanged(newVal);
		});

		maxSpinner.valueProperty().addListener((_, _, newVal) ->
		{
			if (updatingSpinners || newVal == null)
			{
				return;
			}
			onMaxSpinnerChanged(newVal);
		});
	}

	private void onMinSpinnerChanged(int value)
	{
		int oldModelValue = currentPurchaseScoreMin;

		if (!validateNewMinValue(value))
		{
			revertSpinner(minSpinner, oldModelValue);
			return;
		}

		boolean updateOk = setPurchaseScoreMin(value);
		statusLabel.setText(""); //$NON-NLS-1$
		if (!updateOk)
		{
			// Reachable only on an increase (newMin > currentMax), matching the old
			// frame's min-increase/value handlers; a decrease can never fail here,
			// so for a decrease this is a defensive placeholder that never fires.
			statusLabel.setText(LanguageBundle.getString("in_Prefs_minExceedMax")); //$NON-NLS-1$
		}

		updatePurchaseScoreMin(oldModelValue);
	}

	private void onMaxSpinnerChanged(int value)
	{
		int oldModelValue = currentPurchaseScoreMax;

		if (!validateNewMaxValue(value))
		{
			revertSpinner(maxSpinner, oldModelValue);
			return;
		}

		boolean updateOk = setPurchaseScoreMax(value);
		statusLabel.setText(""); //$NON-NLS-1$
		if (!updateOk)
		{
			statusLabel.setText(LanguageBundle.getString("in_Prefs_maxBelowMin")); //$NON-NLS-1$
		}

		updatePurchaseScoreMax(oldModelValue);
	}

	private void revertSpinner(Spinner<Integer> spinner, int value)
	{
		updatingSpinners = true;
		spinner.getValueFactory().setValue(value);
		updatingSpinners = false;
	}

	private boolean validateNewMaxValue(int value)
	{
		if (!Globals.checkRule(RuleConstants.ABILRANGE) && (value > statMax))
		{
			statusLabel.setText(LanguageBundle.getFormattedString("in_Prefs_mayNotInc", statMax)); //$NON-NLS-1$
			return false;
		}
		return true;
	}

	private boolean validateNewMinValue(int value)
	{
		int unconditionalMin = Math.min(0, statMin);

		if (!Globals.checkRule(RuleConstants.ABILRANGE) && (value < statMin))
		{
			statusLabel.setText(LanguageBundle.getFormattedString("in_Prefs_mayNotDec", statMin)); //$NON-NLS-1$
			return false;
		}

		if (value < unconditionalMin)
		{
			statusLabel.setText(LanguageBundle.getFormattedString("in_Prefs_mayNotDec", unconditionalMin)); //$NON-NLS-1$
			return false;
		}
		return true;
	}

	/**
	 * Populate the methods combo, port of
	 * {@code PurchaseModeFrame.initializeCurrentPurchaseMethods}.
	 */
	private void initializeCurrentPurchaseMethods()
	{
		Collection<PointBuyMethod> methods = SettingsHandler.getGameAsProperty().get().getModeContext()
			.getReferenceContext().getConstructedCDOMObjects(PointBuyMethod.class);

		// Show methods with the highest point budget first.
		methodCombo.setItems(FXCollections.observableArrayList(sortedByPointsDescending(methods)));

		// Show "name (points)" in both the dropdown and the selected value, while
		// keeping the items as PointBuyMethod objects so selection logic is unchanged.
		methodCombo.setConverter(new StringConverter<>()
		{
			@Override
			public String toString(PointBuyMethod method)
			{
				if (method == null)
				{
					return ""; //$NON-NLS-1$
				}
				return method.getDisplayName() + " (" + method.getPointFormula() + ")"; //$NON-NLS-1$ //$NON-NLS-2$
			}

			@Override
			public PointBuyMethod fromString(String string)
			{
				return null;
			}
		});

		methodCombo.getSelectionModel().selectedItemProperty().addListener(
			(_, _, newVal) -> currentPurchaseMethodsActionPerformed(newVal));

		currentPurchaseMethodsActionPerformed(methodCombo.getSelectionModel().getSelectedItem());
	}

	/**
	 * Orders purchase methods by points, highest first. Point formulas are normally plain
	 * integers; a non-numeric formula sorts last rather than failing. The sort is stable,
	 * so methods with equal points keep their original order.
	 *
	 * @param methods the methods to order
	 * @return a new list in display order
	 */
	static List<PointBuyMethod> sortedByPointsDescending(Collection<PointBuyMethod> methods)
	{
		List<PointBuyMethod> sorted = new ArrayList<>(methods);
		sorted.sort(Comparator.comparingInt(PurchaseModeController::pointsOf).reversed());
		return sorted;
	}

	/** Parses a method's point formula; a non-numeric formula sorts lowest. */
	private static int pointsOf(PointBuyMethod method)
	{
		try
		{
			return Integer.parseInt(method.getPointFormula().trim());
		}
		catch (NumberFormatException _)
		{
			return Integer.MIN_VALUE;
		}
	}

	/**
	 * Display info about the selected purchase method, port of
	 * {@code PurchaseModeFrame.currentPurchaseMethodsActionPerformed}.
	 */
	private void currentPurchaseMethodsActionPerformed(PointBuyMethod method)
	{
		if (method == null)
		{
			removeMethodButton(false);
			pointsField.setText(""); //$NON-NLS-1$
		}
		else
		{
			pointsField.setText(method.getPointFormula());
			removeMethodButton(!isProtected(method));
		}
	}

	private void removeMethodButton(boolean hasSelection)
	{
		// Open Question 2: PointBuyMethod carries no "bundled default" flag; its
		// only source signal is getSourceURI(), which is shared by bundled and
		// saved user methods and so cannot distinguish them. Falling back to the
		// old frame's behavior: Remove is enabled whenever a method is selected.
		removeButton.setDisable(!hasSelection);
	}

	/** Returns true if {@code method} is a protected standard name with no custom override. */
	boolean isProtected(PointBuyMethod method)
	{
		if (method == null)
		{
			return false;
		}
		return standardMethodNames.contains(method.getDisplayName().toLowerCase(Locale.ROOT));
	}

	/** Test seam: replaces the standard method name set without touching the filesystem. */
	void setStandardMethodNamesForTest(Set<String> names)
	{
		this.standardMethodNames = Set.copyOf(names);
	}

	/** Test seam: replaces the standard formulas map without touching the filesystem. */
	void setStandardFormulasForTest(Map<String, String> byLowerName)
	{
		this.standardFormulas = Map.copyOf(byLowerName);
	}

	/** Test seam: exposes the method combo for direct manipulation in tests. */
	ComboBox<PointBuyMethod> getMethodComboForTest()
	{
		return methodCombo;
	}

	/** Test seam: exposes the Remove button for state assertions in tests. */
	Button getRemoveButtonForTest()
	{
		return removeButton;
	}

	@FXML
	void onNew()
	{
		// We are on the FX thread (FXML onAction). Build the modal dialog directly
		// rather than via PanelFromResource.showAndBlock, which asserts off-FX.
		try
		{
			FXMLLoader loader = new FXMLLoader(
				NewPurchaseMethodDialogController.class.getResource("NewPurchaseMethodDialog.fxml"),
				LanguageBundle.getBundle());
			Scene scene = loader.load();

			Stage stage = new Stage();
			stage.setTitle(LanguageBundle.getString("in_Prefs_newPurchaseMethodTitle")); //$NON-NLS-1$
			stage.initOwner(root.getScene().getWindow());
			stage.initModality(Modality.WINDOW_MODAL);
			stage.setScene(scene);
			stage.sizeToScene();
			stage.showAndWait();

			NewPurchaseMethodDialogController controller = loader.getController();
			if (controller.isCancelled())
			{
				return;
			}

			addOrOverrideMethod(controller.getEnteredName(), controller.getEnteredPoints());
		}
		catch (final IOException e)
		{
			Logging.errorPrint("Unable to load new purchase method dialog", e); //$NON-NLS-1$
		}
	}

	/**
	 * Adds a new purchase method to the combo, or overrides an existing same-named method
	 * (compared case-insensitively). Called by {@link #onNew} after the user confirms the
	 * new-method dialog, and exposed package-visible for unit testing.
	 *
	 * @param methodName the name entered by the user
	 * @param points     the point budget entered by the user
	 */
	void addOrOverrideMethod(String methodName, int points)
	{
		PointBuyMethod existing = methodCombo.getItems().stream()
			.filter(m -> m.getDisplayName().equalsIgnoreCase(methodName))
			.findFirst().orElse(null);
		if (existing != null)
		{
			existing.setPointFormula(Integer.toString(points));
			methodCombo.getSelectionModel().select(existing);
		}
		else
		{
			PointBuyMethod pbm = new PointBuyMethod();
			pbm.setName(methodName);
			pbm.setPointFormula(Integer.toString(points));
			methodCombo.getItems().add(pbm);
			methodCombo.getSelectionModel().select(pbm);
		}
	}

	@FXML
	void onRemove()
	{
		final PointBuyMethod selected = methodCombo.getSelectionModel().getSelectedItem();
		if (selected == null)
		{
			return;
		}
		String lower = selected.getDisplayName().toLowerCase(Locale.ROOT);
		methodCombo.getItems().remove(selected);
		String standardFormula = standardFormulas.get(lower);
		if (standardFormula != null)
		{
			PointBuyMethod standard = new PointBuyMethod();
			standard.setName(selected.getDisplayName());
			standard.setPointFormula(standardFormula);
			methodCombo.getItems().add(standard);
		}
		methodCombo.getSelectionModel().clearSelection();
		// Defensive: removing the selected item fires the selectedItemProperty listener,
		// but clearSelection() on an already-null selection is a no-op.  Call explicitly
		// to guarantee the points field and Remove state are reset even if the list-change
		// event does not reliably fire (e.g. in headless test harnesses or future JFX changes).
		currentPurchaseMethodsActionPerformed(null);
	}

	@FXML
	void onReset(ActionEvent event)
	{
		copySavedToCurrent();
		seedKnownCosts();

		updatingSpinners = true;
		minSpinner.getValueFactory().setValue(currentPurchaseScoreMin);
		maxSpinner.getValueFactory().setValue(currentPurchaseScoreMax);
		updatingSpinners = false;

		initializeCurrentPurchaseMethods();
	}

	void onOk(ActionEvent event)
	{
		okPressed = true;
		keepNewValues();
		CustomData.writePurchaseModeConfiguration();
		hideWindow();
	}

	void onCancel(ActionEvent event)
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

	// ------------------------------------------------------------------
	// Ported PurchaseModel logic
	// ------------------------------------------------------------------

	/** Port of {@code PurchaseModel.initValues}. */
	private void initValues()
	{
		final GameMode gameMode = SettingsHandler.getGameAsProperty().get();
		int[] scoreCosts = gameMode.getAbilityScoreCost();

		savedValues = new ArrayList<>();

		if (scoreCosts != null)
		{
			savedPurchaseScoreMin = gameMode.getPurchaseScoreMin();
			savedPurchaseScoreMax = gameMode.getPurchaseScoreMax();

			for (int i = savedPurchaseScoreMin; i <= savedPurchaseScoreMax; ++i)
			{
				int index = i - savedPurchaseScoreMin;
				savedValues.add(new int[]{i, scoreCosts[index]});
			}
		}
		else
		{
			savedPurchaseScoreMin = 10;
			savedPurchaseScoreMax = 10;
			savedValues.add(new int[]{10, 0});
		}

		seedKnownCosts();
	}

	/**
	 * (Re)seed {@link #knownCosts} from the saved curve so every authored score has
	 * its real cost on record. Called on init and on reset, so a reset forgets any
	 * unsaved cost edits, consistent with the rest of {@link #onReset}.
	 */
	private void seedKnownCosts()
	{
		knownCosts.clear();
		for (int[] saved : savedValues)
		{
			knownCosts.put(saved[0], saved[1]);
		}
	}

	/** Port of {@code PurchaseModel.copySavedToCurrent}. */
	private void copySavedToCurrent()
	{
		currentPurchaseScoreMin = savedPurchaseScoreMin;
		currentPurchaseScoreMax = savedPurchaseScoreMax;

		currentValues.clear();
		final int nrEntries = (currentPurchaseScoreMax - currentPurchaseScoreMin) + 1;
		for (int i = 0; i < nrEntries; ++i)
		{
			int[] saved = savedValues.get(i);
			currentValues.add(new CostRow(saved[0], saved[1]));
		}
	}

	private int getPurchaseScoreMin()
	{
		return currentPurchaseScoreMin;
	}

	private int getPurchaseScoreMax()
	{
		return currentPurchaseScoreMax;
	}

	/** Port of {@code PurchaseModel.setPurchaseScoreMin}. */
	private boolean setPurchaseScoreMin(int purchaseScoreMin)
	{
		if (purchaseScoreMin <= currentPurchaseScoreMax)
		{
			currentPurchaseScoreMin = purchaseScoreMin;
			return true;
		}
		return false;
	}

	/** Port of {@code PurchaseModel.setPurchaseScoreMax}. */
	private boolean setPurchaseScoreMax(int purchaseScoreMax)
	{
		if ((purchaseScoreMax >= 0) && (purchaseScoreMax >= currentPurchaseScoreMin))
		{
			currentPurchaseScoreMax = purchaseScoreMax;
			return true;
		}
		return false;
	}

	/** Port of {@code PurchaseModeFrame.updatePurchaseScoreMin}. */
	private void updatePurchaseScoreMin(int oldValue)
	{
		int score = getPurchaseScoreMin();
		if (oldValue != score)
		{
			prependRows(score - oldValue);
		}
	}

	/** Port of {@code PurchaseModeFrame.updatePurchaseScoreMax}. */
	private void updatePurchaseScoreMax(int oldValue)
	{
		int score = getPurchaseScoreMax();
		if (oldValue != score)
		{
			appendRows(score - oldValue);
		}
	}

	/**
	 * The authored cost for {@code score}. If the score's cost is on record it is
	 * returned directly; otherwise the score inherits the cost of the nearest known
	 * score below it (the previous-score carry-forward rule that
	 * {@link GameMode#getAbilityScoreCost()} uses to fill holes). If nothing is known
	 * at or below the score, the smallest known score above it is used; if nothing is
	 * known at all, 0.
	 */
	private int costForScore(int score)
	{
		Integer exact = knownCosts.get(score);
		if (exact != null)
		{
			return exact;
		}

		int bestBelow = Integer.MIN_VALUE;
		int bestBelowCost = 0;
		int bestAbove = Integer.MAX_VALUE;
		int bestAboveCost = 0;
		for (Map.Entry<Integer, Integer> entry : knownCosts.entrySet())
		{
			int knownScore = entry.getKey();
			if (knownScore < score && knownScore > bestBelow)
			{
				bestBelow = knownScore;
				bestBelowCost = entry.getValue();
			}
			else if (knownScore > score && knownScore < bestAbove)
			{
				bestAbove = knownScore;
				bestAboveCost = entry.getValue();
			}
		}

		if (bestBelow != Integer.MIN_VALUE)
		{
			return bestBelowCost;
		}
		if (bestAbove != Integer.MAX_VALUE)
		{
			return bestAboveCost;
		}
		return 0;
	}

	/** Port of {@code PurchaseModel.appendRows}. Positive nrRows appends; negative removes from the end. */
	private void appendRows(int nrRows)
	{
		if (nrRows < 0)
		{
			// range shrank from the top: drop the now-out-of-range high-score rows
			// (old PurchaseModeFrame truncated via Arrays.copyOf on shrink)
			for (int i = 0; i < -nrRows && !currentValues.isEmpty(); ++i)
			{
				currentValues.removeLast();
			}
			return;
		}

		for (int i = 0; i < nrRows; ++i)
		{
			final int score = ((i + currentPurchaseScoreMax) - nrRows) + 1;
			currentValues.add(new CostRow(score, costForScore(score)));
		}
	}

	/** Port of {@code PurchaseModel.prependRows}. Positive nrRows removes rows, negative adds. */
	private void prependRows(int nrRows)
	{
		if (nrRows > 0)
		{
			// removing rows from the front
			currentValues.subList(0, nrRows).clear();
		}
		else if (nrRows < 0)
		{
			// adding rows to the front
			int toAdd = Math.abs(nrRows);
			for (int i = 0; i < toAdd; ++i)
			{
				final int score = i + currentPurchaseScoreMin;
				currentValues.add(i, new CostRow(score, costForScore(score)));
			}
		}
	}

	/** Port of {@code PurchaseModel.keepNewValues}. */
	private void keepNewValues()
	{
		final GameMode gameMode = SettingsHandler.getGameAsProperty().get();
		gameMode.clearPointBuyStatCosts();

		for (int i = currentPurchaseScoreMin; i <= currentPurchaseScoreMax; ++i)
		{
			PointBuyCost pbc = new PointBuyCost();
			pbc.setName(Integer.toString(i));
			pbc.setBuyCost(currentValues.get(i - currentPurchaseScoreMin).getCost());
			gameMode.addPointBuyStatCost(pbc);
		}

		AbstractReferenceContext ref = gameMode.getModeContext().getReferenceContext();
		Collection<PointBuyMethod> methods = new ArrayList<>(ref.getConstructedCDOMObjects(PointBuyMethod.class));
		for (PointBuyMethod pbm : methodCombo.getItems())
		{
			PointBuyMethod masterPBM = ref.silentlyGetConstructedCDOMObject(PointBuyMethod.class, pbm.getKeyName());
			if (masterPBM == null)
			{
				ref.importObject(pbm);
			}
			else
			{
				methods.remove(masterPBM);
				masterPBM.setPointFormula(pbm.getPointFormula());
			}
		}
		for (final PointBuyMethod pbm : methods)
		{
			ref.forget(pbm);
		}
	}

	/**
	 * A single ability-score row: an immutable score and an editable cost.
	 */
	public static final class CostRow
	{
		private final int score;
		private final IntegerProperty cost;

		private CostRow(int score, int cost)
		{
			this.score = score;
			this.cost = new SimpleIntegerProperty(cost);
		}

		public int getScore()
		{
			return score;
		}

		public IntegerProperty costProperty()
		{
			return cost;
		}

		public int getCost()
		{
			return cost.get();
		}

		public void setCost(int value)
		{
			cost.set(value);
		}
	}
}
