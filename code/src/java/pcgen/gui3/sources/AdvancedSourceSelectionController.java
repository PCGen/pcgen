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
package pcgen.gui3.sources;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.logging.Logger;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;

import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.binding.Bindings;
import javafx.collections.FXCollections;
import javafx.collections.ListChangeListener;
import javafx.collections.ObservableList;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.scene.control.ButtonBar.ButtonData;
import javafx.scene.control.TextInputDialog;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.SelectionMode;
import javafx.scene.control.TextField;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeTableColumn;
import javafx.scene.control.TreeTableRow;
import javafx.scene.control.TreeTableView;
import javafx.scene.image.ImageView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.web.WebView;
import javafx.stage.Window;
import javafx.util.Callback;

import pcgen.cdom.enumeration.ListKey;
import pcgen.cdom.enumeration.ObjectKey;
import pcgen.cdom.enumeration.StringKey;
import pcgen.core.Campaign;
import pcgen.core.campaign.CampaignAdditionPlanner;
import pcgen.core.campaign.CampaignAvailability;
import pcgen.core.campaign.CampaignRejectionDiagnosis;
import pcgen.core.campaign.CampaignDependencyOrder;
import pcgen.core.GameMode;
import pcgen.gui2.UIPropertyContext;
import pcgen.gui2.tools.Icons;
import pcgen.system.FacadeFactory;
import pcgen.system.LanguageBundle;

import org.apache.commons.lang3.StringUtils;

/** Controls the Advanced source-selection tab, its campaign trees, preview and save actions. */
public class AdvancedSourceSelectionController implements AutoCloseable
{
	private static final UIPropertyContext CONTEXT =
			UIPropertyContext.createContext("advancedSourceSelectionPanel"); //$NON-NLS-1$
	private static final String PROP_SELECTED_GAME = "selectedGame"; //$NON-NLS-1$
	private static final String PROP_SELECTED_SOURCES = "selectedSources."; //$NON-NLS-1$

	private static final Logger LOG = Logger.getLogger(AdvancedSourceSelectionController.class.getName());

	@FXML
	private Button btnFilterClear;

	@FXML
	private Button btnAddSelected;

	@FXML
	private Button btnRemoveSelected;

	@FXML
	private Button btnUnloadAll;

	@FXML
	private Button btnSave;

	@FXML
	private CheckBox chkAlwaysAdvanced;

	@FXML
	private TextField fldSearch;

	@FXML
	private ComboBox<GameMode> cmbGameMode;

	@FXML
	private TreeTableView<SourceTreeNode> treeAvailable;

	@FXML
	private TreeTableColumn<SourceTreeNode, String> colAvailableName;

	@FXML
	private TreeTableColumn<SourceTreeNode, String> colAvailableBookType;

	@FXML
	private TreeTableColumn<SourceTreeNode, String> colAvailableStatus;

	@FXML
	private TreeTableColumn<SourceTreeNode, String> colAvailableLoaded;

	@FXML
	private TreeTableView<SourceTreeNode> treeSelected;

	@FXML
	private TreeTableColumn<SourceTreeNode, String> colSelectedName;

	@FXML
	private WebView infoPane;

	private SourceInfoRenderer infoRenderer;

	/**
	 * The campaigns chosen on this tab. Backed by {@link #model} once
	 * {@link #setModel} runs; an empty standalone list until then, so the
	 * controller is usable in isolation (e.g. FXML preview).
	 */
	private ObservableList<Campaign> selectedCampaigns = FXCollections.observableArrayList();

	private SourceSelectionModel model;

	private Runnable onUnloadAllRequested;
	/** Title shared by the Save prompt and both of its outcomes. */
	private static final String SAVE_TITLE = "in_src_saveTitle";

	private Consumer<SourceBundle> onSaveRequested;

	/** The sources already on offer, for deciding whether a Save name is free. */
	private Supplier<List<SourceBundle>> existingSources;

	/** Asks the user what to call the selection. Replaceable so tests raise no modal. */
	private Function<String, Optional<String>> namePrompt = this::promptForName;

	/** Asks before replacing a saved selection. Replaceable so tests raise no modal. */
	private Predicate<SourceSaveDecision> saveConfirmation =
			this::confirmOverwrite;

	/**
	 * How each offered campaign stands against the current selection, for the
	 * available tree's row marking. Recomputed whenever the selection or the
	 * offered list changes rather than per cell repaint: the cost is one engine
	 * call per campaign, which is cheap once but not on every scroll tick.
	 */
	private Map<Campaign, CampaignAvailability.Status> availability = Map.of();

	/**
	 * Why each marked campaign is marked, for its tooltip. Computed with the
	 * statuses rather than in the cell: diagnosing a campaign costs two engine
	 * calls, which is affordable once per selection change but not on every
	 * repaint of every visible row.
	 */
	private Map<Campaign, String> availabilityReasons = Map.of();

	/** Initializes the FXML controls, source preview and row-activation handlers. */
	@FXML
	protected void initialize()
	{
		LOG.fine("Initialize AdvancedSourceSelectionController");
		infoRenderer = new SourceInfoRenderer(infoPane.getEngine());
		btnFilterClear.setGraphic(new ImageView(Icons.CloseX9.asJavaFX()));
		cmbGameMode.setCellFactory(new GameModeCellFactory());

		treeAvailable.setColumnResizePolicy(TreeTableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
		treeSelected.setColumnResizePolicy(TreeTableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
		treeAvailable.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);
		treeSelected.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);
		btnSave.disableProperty().bind(Bindings.isEmpty(selectedCampaigns));

		bindAvailableColumns();
		bindSelectedColumns();

		// Either tree drives the bottom info pane: whichever was clicked last
		// shows its leaf's HTML. The legacy mirrors this — the panel listens to
		// both selection models with the same handler.
		treeAvailable.getSelectionModel().selectedItemProperty()
				.addListener((obs, old, item) -> showInfoFor(item));
		treeSelected.getSelectionModel().selectedItemProperty()
				.addListener((obs, old, item) -> showInfoFor(item));

		// Each tree acts on its own rows: the available tree adds them, the
		// selected tree takes them back.
		activateRowsWith(treeAvailable, () -> onAddSelectedAction(null));
		activateRowsWith(treeSelected, () -> onRemoveSelectedAction(null));

		// Enter in the search field is swallowed so it does not bubble to the
		// dialog's default Load button and close the dialog mid-search; filtering
		// is live via the searchQuery binding (see setModel).
		fldSearch.setOnAction(ActionEvent::consume);
	}

	/**
	 * Makes Enter and double-clicks on campaign rows act on the selection.
	 * Empty rows, group headings and column headers do not activate campaigns.
	 * Enter is always consumed to keep it from reaching the dialog's default Load
	 * button; other keys, including Escape, propagate normally.
	 *
	 * @param control the tree whose rows are to be actionable
	 * @param action what to do with the selected rows
	 */
	static void activateRowsWith(TreeTableView<SourceTreeNode> control, Runnable action)
	{
		control.addEventHandler(KeyEvent.KEY_PRESSED, event -> {
			if (event.getCode() == KeyCode.ENTER)
			{
				event.consume();
				action.run();
			}
		});
		control.setRowFactory(_ -> {
			var row = new TreeTableRow<SourceTreeNode>();
			row.setOnMouseClicked(event -> {
				if (event.getButton() == MouseButton.PRIMARY && event.getClickCount() == 2
						&& row.getItem() instanceof SourceTreeNode.Leaf)
				{
					action.run();
				}
			});
			return row;
		});
	}

	/** Configures available-source column values and cached availability markings. */
	private void bindAvailableColumns()
	{
		colAvailableName.setCellValueFactory(cellData -> {
			var treeItem = cellData.getValue();
			var sourceNode = treeItem.getValue();
			return new ReadOnlyObjectWrapper<>(sourceNode.displayLabel());
		});
		colAvailableName.setCellFactory(_ ->
				new SourceAvailabilityCell(() -> availability, campaign -> availabilityReasons.get(campaign)));
		colAvailableBookType.setCellValueFactory(v ->
				new ReadOnlyObjectWrapper<>(campaignOf(v.getValue())
						.map(c -> c.getListAsString(ListKey.BOOK_TYPE)).orElse("")));
		colAvailableStatus.setCellValueFactory(v ->
				new ReadOnlyObjectWrapper<>(campaignOf(v.getValue())
						.map(c -> c.getSafe(ObjectKey.STATUS).toString()).orElse("")));
		colAvailableLoaded.setCellValueFactory(v ->
				new ReadOnlyObjectWrapper<>(campaignOf(v.getValue()).isPresent() ? "Loaded" : "Not loaded"));
	}

	/** Configures the selected-source name column. */
	private void bindSelectedColumns()
	{
		colSelectedName.setCellValueFactory(cellData -> {
			var treeItem = cellData.getValue();
			var sourceNode = treeItem.getValue();
			return new ReadOnlyObjectWrapper<>(sourceNode.displayLabel());
		});
	}

	/**
	 * Clears the search text so all campaigns for the current game mode are offered again.
	 *
	 * @param actionEvent the clear-button action event
	 */
	@FXML
	protected void onFilterClearAction(ActionEvent actionEvent)
	{
		fldSearch.setText("");
	}

	/**
	 * Copies every focused leaf in the available tree into the selected list.
	 *
	 * <p>The whole resulting set is validated in one go. Validating candidates
	 * one at a time, as this and the legacy Swing panel used to, rejected a
	 * campaign whose prerequisite sorted later in the tree even when the user
	 * had selected both -- see {@link CampaignAdditionPlanner}. Anything still
	 * refused is reported once, together, rather than one modal per campaign.
	 *
	 * <p>Candidates are offered most-depended-upon first so that any conflict
	 * between mutually exclusive books is settled in favor of the one other
	 * books need, rather than the one that happens to come first in the tree.
	 *
	 * @param event the button action event, or null when invoked by a tree gesture
	 */
	@FXML
	protected void onAddSelectedAction(ActionEvent event)
	{
		var plan = CampaignAdditionPlanner.plan(
				List.copyOf(selectedCampaigns),
				CampaignDependencyOrder.mostDependedUponFirst(selectedLeavesIn(treeAvailable).toList()),
				FacadeFactory::findUnqualified);
		selectedCampaigns.addAll(plan.accepted());
		warnBadCombo(plan.rejected());
	}

	/**
	 * Removes the selected campaign rows from this tab's selection without unloading sources.
	 *
	 * <p>Publisher and setting rows are ignored.
	 *
	 * @param event the button action event, or null when invoked by a tree gesture
	 */
	@FXML
	protected void onRemoveSelectedAction(ActionEvent event)
	{
		selectedCampaigns.removeAll(selectedLeavesIn(treeSelected).toList());
	}

	/**
	 * Requests an unload without discarding this tab's edited selection.
	 *
	 * <p>The engine callback may be canceled while closing a character.
	 *
	 * @param event the button action event
	 */
	@FXML
	protected void onUnloadAllAction(ActionEvent event)
	{
		onUnloadAllRequested.run();
	}

	/**
	 * Reports the campaigns that could not be added, saying why.
	 *
	 * <p>The engine only ever answers "this set does not qualify", so the
	 * dialog used to quote each campaign's own prerequisite expression. That
	 * describes the rule rather than the situation, and is least helpful
	 * exactly when the situation is surprising -- a user who selected every
	 * Pathfinder book while a MultiSet collection was already selected was
	 * shown fourteen expressions and no hint that one selected collection was
	 * behind all of them. {@link CampaignRejectionDiagnosis} works out which of
	 * three things actually happened, and each gets the message that fits it.
	 *
	 * <p>Requirements are still described against the selection as it now
	 * stands, so they answer "what is missing from what you have" rather than
	 * from some intermediate set the user never saw.
	 *
	 * @param rejected the campaigns refused by the completed addition plan
	 */
	private void warnBadCombo(List<Campaign> rejected)
	{
		if (rejected.isEmpty())
		{
			return;
		}
		var context = List.copyOf(selectedCampaigns);
		var diagnoses = CampaignRejectionDiagnosis.diagnose(
				rejected, context, Campaign::getSubCampaigns, FacadeFactory::findUnqualified);
		var problems = new ArrayList<BadComboAlert.Rejection>();
		var covered = new ArrayList<BadComboAlert.Covered>();
		for (var diagnosis : diagnoses)
		{
			var campaign = diagnosis.campaign();
			if (diagnosis.reason() instanceof CampaignRejectionDiagnosis.AlreadyIncluded(Campaign container))
			{
				covered.add(new BadComboAlert.Covered(
						campaign.getDisplayName(), container.getDisplayName()));
			}
			else
			{
				problems.add(rejectionFor(diagnosis.reason(), campaign, context));
			}
		}
		BadComboAlert.build(List.copyOf(problems), List.copyOf(covered), ownerWindow()).showAndWait();
	}

	/**
	 * Supplies raw blocker names or engine requirements for the alert template.
	 *
	 * @param reason the diagnosed cause of rejection
	 * @param campaign the rejected campaign
	 * @param context the current campaign selection
	 * @return the refused campaign and the data describing its obstacle
	 */
	private static BadComboAlert.Rejection rejectionFor(CampaignRejectionDiagnosis.Reason reason, Campaign campaign,
			List<Campaign> context)
	{
		if (reason instanceof CampaignRejectionDiagnosis.ConflictsWith(List<Campaign> blockers))
		{
			return new BadComboAlert.Rejection(campaign.getDisplayName(), "",
					blockers.stream().map(Campaign::getDisplayName).toList());
		}
		return new BadComboAlert.Rejection(campaign.getDisplayName(),
				FacadeFactory.getCampaignInfoFactory().getRequirementsHTMLString(campaign, context));
	}

	/**
	 * The window this panel lives in, so dialogs raised from it open over it
	 * rather than wherever the window manager decides.
	 *
	 * @return the window containing the available-source tree
	 */
	private Window ownerWindow()
	{
		return treeAvailable.getScene().getWindow();
	}

	/**
	 * Shows the highlighted campaign's preview, or clears it for a grouping row or no selection.
	 *
	 * @param item the highlighted tree item, or null when the selection is cleared
	 */
	private void showInfoFor(TreeItem<SourceTreeNode> item)
	{
		if (item == null)
		{
			infoRenderer.clear();
			return;
		}
		campaignOf(item).ifPresentOrElse(
				infoRenderer::renderCampaign, infoRenderer::clear);
	}

	/** Releases the preview's document channel when the source dialog closes. */
	@Override
	public void close()
	{
		infoRenderer.close();
	}

	/**
	 * Registers the Unload All callback without changing the edited selection.
	 *
	 * @param handler the action responsible for unloading sources through the engine
	 */
	public void setOnUnloadAllRequested(Runnable handler)
	{
		this.onUnloadAllRequested = handler;
	}

	/**
	 * Registers the action to invoke for Save Source Selection — persisting this
	 * tab's campaign set as a named custom selection.
	 *
	 * @param handler the action that persists the validated selection
	 */
	public void setOnSaveRequested(Consumer<SourceBundle> handler)
	{
		this.onSaveRequested = handler;
	}

	/**
	 * Supplies the selections already on offer, so a Save name can be checked
	 * against them. Without this every name looks free and the dialog would
	 * shadow a bundled selection or silently duplicate a saved one.
	 *
	 * @param sources supplies the current saved and bundled selections
	 */
	public void setExistingSources(Supplier<List<SourceBundle>> sources)
	{
		this.existingSources = sources;
	}

	/**
	 * Replaces the name prompt without requiring a modal dialog.
	 *
	 * @param prompt receives the suggested name and returns the chosen name, or empty on cancellation
	 */
	void setNamePrompt(Function<String, Optional<String>> prompt)
	{
		this.namePrompt = prompt;
	}

	/**
	 * Replaces the overwrite confirmation without requiring a modal dialog.
	 *
	 * @param confirmation decides whether an existing selection may be overwritten
	 */
	void setSaveConfirmation(Predicate<SourceSaveDecision> confirmation)
	{
		this.saveConfirmation = confirmation;
	}

	/**
	 * Saves this tab's campaign set as a named selection.
	 *
	 * <p>The name is offered pre-filled with the current selection's, which is
	 * how the user overwrites one -- the Swing dialog listed the saved
	 * selections and copied whichever was clicked into its name field, to the
	 * same end.
	 *
	 * @param event the Save button's action event
	 */
	@FXML
	protected void onSaveAction(ActionEvent event)
	{
		var existing = existingSources.get();
		namePrompt.apply(suggestedSaveName(List.copyOf(selectedCampaigns), existing))
				.flatMap(typed -> plannedSave(typed, existing, model.getGameMode(),
						List.copyOf(selectedCampaigns), saveConfirmation, this::reportSaveRefused))
				.ifPresent(onSaveRequested);
	}

	/**
	 * What saving under {@code typed} should store, if anything.
	 *
	 * <p>A name that cannot be used is reported and nothing is stored; one that
	 * would replace an existing selection is stored only if confirmed.
	 *
	 * @param typed the name the user gave
	 * @param existing the selections already on offer
	 * @param mode the game mode the selection belongs to
	 * @param campaigns the campaigns to store
	 * @param confirmation asked before replacing an existing selection
	 * @param report tells the user why a name was refused
	 * @return the selection to store, or empty if the save should not happen
	 */
	static Optional<SourceBundle> plannedSave(String typed, List<SourceBundle> existing, GameMode mode,
			List<Campaign> campaigns, Predicate<SourceSaveDecision> confirmation, Consumer<String> report)
	{
		var decision = SourceSaveDecision.forName(typed, existing);
		if (!decision.canSave())
		{
			decision.message().ifPresent(report);
			return Optional.empty();
		}
		if (decision.needsConfirmation() && !confirmation.test(decision))
		{
			return Optional.empty();
		}
		return Optional.of(new SourceBundle(decision.name(), mode, campaigns, true, null));
	}

	/**
	 * The name to offer in the Save prompt: the one already saved under this
	 * exact campaign set, so re-saving a selection the user opened overwrites
	 * it rather than quietly creating a second copy under a name they have to
	 * retype.
	 *
	 * <p>Bundled selections are skipped: they cannot be saved over, so offering
	 * one's name would walk the user into a refusal. Save is disabled when no
	 * campaigns are selected.
	 *
	 * @param selected the nonempty list of campaigns about to be saved
	 * @param existing the selections already on offer
	 * @return the name to pre-fill, or an empty string
	 */
	static String suggestedSaveName(List<Campaign> selected, List<SourceBundle> existing)
	{
		return existing.stream()
				.filter(SourceBundle::modifiable)
				.filter(bundle -> bundle.campaigns().equals(selected))
				.map(SourceBundle::name)
				.findFirst()
				.orElse("");
	}

	/**
	 * Shows a modal warning over the source-selection window explaining why saving was refused.
	 *
	 * @param message the localized explanation to display
	 */
	private void reportSaveRefused(String message)
	{
		var alert = new Alert(Alert.AlertType.WARNING, message);
		alert.setTitle(LanguageBundle.getString(SAVE_TITLE));
		alert.setHeaderText(null);
		alert.initOwner(ownerWindow());
		alert.showAndWait();
	}

	/**
	 * Prompts for a selection name with the suggested text pre-filled.
	 *
	 * @param suggested the name offered to the user
	 * @return the entered name, or empty if the prompt is canceled
	 */
	private Optional<String> promptForName(String suggested)
	{
		return buildNamePrompt(suggested).showAndWait();
	}

	/**
	 * Builds the name prompt, accepting only nonblank user input.
	 *
	 * @param suggested the proposed name
	 * @return the prompt ready to show
	 */
	TextInputDialog buildNamePrompt(String suggested)
	{
		var dialog = new TextInputDialog(suggested);
		dialog.setTitle(LanguageBundle.getString(SAVE_TITLE));
		dialog.setHeaderText(null);
		dialog.setContentText(LanguageBundle.getString("in_src_savePrompt"));
		dialog.initOwner(ownerWindow());
		dialog.getDialogPane().lookupButton(ButtonType.OK).disableProperty()
				.bind(dialog.getEditor().textProperty().map(String::isBlank));
		return dialog;
	}

	/**
	 * Asks whether the existing saved selection may be replaced.
	 *
	 * @param decision the overwrite decision and its explanatory message
	 * @return true only when the user confirms saving
	 */
	private boolean confirmOverwrite(SourceSaveDecision decision)
	{
		var save = new ButtonType(LanguageBundle.getString("in_save"), ButtonData.OK_DONE);
		var alert = new Alert(Alert.AlertType.CONFIRMATION, "", save, ButtonType.CANCEL);
		alert.setTitle(LanguageBundle.getString(SAVE_TITLE));
		alert.setHeaderText(decision.message().orElse(null));
		alert.initOwner(ownerWindow());
		return alert.showAndWait()
				.filter(button -> button.getButtonData() == ButtonData.OK_DONE)
				.isPresent();
	}

	/**
	 * Reports whether the Advanced tab should be the default on reopen.
	 *
	 * @return whether the Always Advanced check box is selected
	 */
	public boolean isAlwaysAdvanced()
	{
		return chkAlwaysAdvanced.isSelected();
	}

	/**
	 * Shows the remembered state of "always use advanced sources".
	 *
	 * @param alwaysAdvanced whether the box should be ticked
	 */
	public void setAlwaysAdvanced(boolean alwaysAdvanced)
	{
		chkAlwaysAdvanced.setSelected(alwaysAdvanced);
	}

	/**
	 * Builds the bundle from the selected campaigns, falling back to the first selected available campaign.
	 *
	 * @return the bundle to load, or empty when no game mode or campaign is selected
	 */
	public Optional<SourceBundle> getSelectedSource()
	{
		var gameMode = cmbGameMode.getValue();
		if (gameMode == null)
		{
			return Optional.empty();
		}
		if (!selectedCampaigns.isEmpty())
		{
			var snapshot = List.copyOf(selectedCampaigns);
			return Optional.of(new SourceBundle(null, gameMode, snapshot, false, null));
		}
		return selectedLeavesIn(treeAvailable).findFirst().map(c ->
				new SourceBundle(c.getDisplayName(), gameMode, List.of(c), false, null));
	}

	/**
	 * Persists the committed choice as the remembered defaults: the game mode and,
	 * keyed by that mode, the campaign names actually loaded. Call only when the
	 * user commits the dialog with Load/OK on the Advanced tab, passing the bundle
	 * being loaded (not {@code null}) — browsing then canceling, or loading from
	 * the Basic tab, must not overwrite the Advanced memory.
	 *
	 * @param loaded the bundle being loaded
	 * @see #rememberSelection(GameMode, List)
	 */
	public void commitSelection(SourceBundle loaded)
	{
		rememberSelection(loaded.gameMode(), loaded.campaigns());
	}

	/**
	 * Records {@code campaigns} as the Advanced tab's selection for
	 * {@code mode}, so the tab restores them next time it is opened there.
	 *
	 * <p>Static because the sources of a character being opened have to be
	 * remembered without a dialog existing to remember them -- the legacy
	 * dialog did this by holding an instance alive between showings.
	 *
	 * <p>Keys and values use {@link GameMode#getName()} and
	 * {@link Campaign#toString()}, which is what the settings file has always
	 * held and what the legacy dialog wrote.
	 *
	 * @param mode the game mode the campaigns belong to
	 * @param campaigns the campaigns to remember
	 */
	public static void rememberSelection(GameMode mode, List<Campaign> campaigns)
	{
		CONTEXT.setProperty(PROP_SELECTED_GAME, mode.getName());
		String names = campaigns.stream()
				.map(Campaign::toString)
				.collect(Collectors.joining("|")); //$NON-NLS-1$
		CONTEXT.setProperty(PROP_SELECTED_SOURCES + mode.getName(), names);
	}

	/**
	 * Extracts selected campaign leaves while ignoring grouping rows and absent items.
	 *
	 * @param tree the available or selected campaign tree
	 * @return the selected campaigns in the selection model's encounter order
	 */
	private static Stream<Campaign> selectedLeavesIn(TreeTableView<SourceTreeNode> tree)
	{
		return tree.getSelectionModel().getSelectedItems().stream()
				.filter(Objects::nonNull)
				.flatMap(item -> campaignOf(item).stream());
	}

	/**
	 * Extracts the campaign represented by a tree item.
	 *
	 * @param item the tree item to inspect
	 * @return its campaign, or empty for a publisher or setting row
	 */
	private static Optional<Campaign> campaignOf(TreeItem<SourceTreeNode> item)
	{
		return item.getValue() instanceof SourceTreeNode.Leaf(Campaign campaign) ? Optional.of(campaign) : Optional.empty();
	}

	/**
	 * Binds this tab to its shared {@link SourceSelectionModel}: the Selected
	 * tree now reflects the model's campaign list, and the available tree
	 * follows the model's game mode. The Basic tab projects onto the same model,
	 * so a Basic selection lands here through this binding.
	 *
	 * @param sourceModel the shared source-selection state
	 */
	public void setModel(SourceSelectionModel sourceModel)
	{
		this.model = sourceModel;
		this.selectedCampaigns = sourceModel.getSelectedCampaigns();
		btnSave.disableProperty().bind(Bindings.isEmpty(selectedCampaigns));

		// Selected list changes drive the right-side tree rebuild.
		selectedCampaigns.addListener((ListChangeListener<Campaign>) _ -> {
			treeSelected.setRoot(buildTree(selectedCampaigns, true));
			refreshAvailability();
		});
		treeSelected.setRoot(buildTree(selectedCampaigns, true));

		// The available tree mirrors the model's maintained availableCampaigns
		// list (recomputed by the model on game-mode or search-query change).
		var available = model.getAvailableCampaigns();
		available.addListener((ListChangeListener<Campaign>) _ -> {
			refreshAvailability();
			refreshAvailableTree();
		});

		// Seed the model's game mode (unless already set, e.g. by a Basic
		// projection) before binding, so there is a single value to react to.
		if (model.getGameMode() == null)
		{
			model.setGameMode(resolveDefaultGameMode());
		}

		// The combo's value and the model's game mode are one store; likewise the
		// search field and the model's query. Write only through the model.
		cmbGameMode.valueProperty().bindBidirectional(model.gameModeProperty());
		fldSearch.textProperty().bindBidirectional(model.searchQueryProperty());

		// Swap the selected campaigns to the new mode's remembered set when the
		// user switches mode (persistence of the choice happens only on Load/OK).
		model.gameModeProperty().addListener((_, _, mode) -> onGameModeChanged(mode));
		onGameModeChanged(model.getGameMode());

		// Reflect the initial mode into the tree once.
		refreshAvailability();
		refreshAvailableTree();
	}

	/** Collapses the available catalog by default and reveals matching books during a search. */
	private void refreshAvailableTree()
	{
		treeAvailable.setRoot(buildTree(model.getAvailableCampaigns(),
				StringUtils.isNotBlank(model.getSearchQuery())));
	}

	/**
	 * Recomputes how each offered campaign stands against the selection, and
	 * repaints the available tree so the marking follows.
	 *
	 * <p>A refresh is needed because the cells are only told that their row's
	 * data changed when the row itself changes, and here nothing about the row
	 * has: what changed is the selection it is judged against.
	 */
	private void refreshAvailability()
	{
		var selected = List.copyOf(selectedCampaigns);
		availability = CampaignAvailability.classify(
				List.copyOf(model.getAvailableCampaigns()),
				selected,
				Campaign::getSubCampaigns,
				FacadeFactory::findUnqualified);
		var marked = availability.entrySet().stream()
				.filter(entry -> entry.getValue() != CampaignAvailability.Status.ADDABLE)
				.map(Map.Entry::getKey)
				.toList();
		availabilityReasons = describeAll(marked, selected);
		treeAvailable.refresh();
	}

	/**
	 * Explains every marked campaign in one pass.
	 *
	 * <p>These are the same diagnoses the warning dialog gives, so the tree and
	 * the dialog cannot contradict each other -- the tree simply says it before
	 * the user clicks Add rather than after.
	 *
	 * @param marked the campaigns marked blocked or already included
	 * @param selected the current campaign selection
	 * @return the cached tooltip explanation for each marked campaign
	 */
	private static Map<Campaign, String> describeAll(List<Campaign> marked, List<Campaign> selected)
	{
		Map<Campaign, String> reasons = new IdentityHashMap<>();
		CampaignRejectionDiagnosis.diagnose(marked, selected,
						Campaign::getSubCampaigns, FacadeFactory::findUnqualified)
				.forEach(diagnosis -> reasons.put(diagnosis.campaign(), tipFor(diagnosis.reason())));
		return Collections.unmodifiableMap(reasons);
	}

	/**
	 * Formats a rejection diagnosis as plain text suitable for a tooltip.
	 *
	 * @param reason the diagnosed rejection or inclusion reason
	 * @return the localized explanation without HTML markup
	 */
	private static String tipFor(CampaignRejectionDiagnosis.Reason reason)
	{
		return switch (reason)
		{
			case CampaignRejectionDiagnosis.AlreadySelected _ ->
					LanguageBundle.getString("in_src_tipAlreadySelected");
			case CampaignRejectionDiagnosis.AlreadyIncluded(Campaign container) ->
					LanguageBundle.getFormattedString(
							"in_src_tipAlreadyIncluded", container.getDisplayName());
			case CampaignRejectionDiagnosis.ConflictsWith(List<Campaign> blockers) ->
					LanguageBundle.getFormattedString("in_src_tipBlockedBySelected",
							blockers.stream().map(Campaign::getDisplayName)
									.collect(Collectors.joining(", ")));
			case CampaignRejectionDiagnosis.Unmet _ ->
					LanguageBundle.getString("in_src_tipUnmetRequirements");
		};
	}

	/**
	 * Reacts to a user mode switch: replace the selected campaigns (which belong
	 * to the old mode) with the new mode's remembered set. The Basic projection
	 * sets the mode then replaces campaigns, so its {@code setAll} runs after this
	 * and wins (see {@link SourceSelectionDialogPane#project}).
	 *
	 * @param mode the newly selected game mode, or null to clear the selection
	 */
	private void onGameModeChanged(GameMode mode)
	{
		selectedCampaigns.setAll(rememberedCampaignsFor(mode));
	}

	/**
	 * The campaigns to pre-select for {@code mode}: the set remembered under
	 * {@link #PROP_SELECTED_SOURCES} for this mode, or the mode's default data set
	 * when nothing is remembered. Names that no longer resolve to a supported
	 * campaign are skipped with a warning — a stale config must never be fatal.
	 *
	 * @param mode the game mode whose sources should be restored, or null for none
	 * @return the remembered or default campaigns, or an empty list when no mode is selected
	 */
	private List<Campaign> rememberedCampaignsFor(GameMode mode)
	{
		if (mode == null)
		{
			return List.of();
		}
		String remembered = CONTEXT.getProperty(PROP_SELECTED_SOURCES + mode.getName(), null);
		List<String> names = (remembered == null || remembered.isBlank())
				? mode.getDefaultDataSetList()
				: List.of(remembered.split("\\|")); //$NON-NLS-1$
		List<Campaign> available = StreamSupport
				.stream(FacadeFactory.getSupportedCampaigns(mode).spliterator(), false)
				.toList();
		return resolveCampaigns(names, available);
	}

	/**
	 * Resolves campaign {@code names} against the {@code available} campaigns,
	 * matching on {@link Campaign#toString()} (the key the legacy Swing dialog
	 * reads and writes). A name that no longer resolves is skipped with a warning
	 * rather than failing — a stale config must never be fatal. Package-private
	 * for unit testing.
	 *
	 * @param names the remembered campaign names
	 * @param available the campaigns supported by the game mode
	 * @return the available matches in remembered-name order
	 */
	static List<Campaign> resolveCampaigns(List<String> names, List<Campaign> available)
	{
		Map<String, Campaign> byName = new HashMap<>();
		available.forEach(c -> byName.put(c.toString(), c));

		List<Campaign> resolved = new ArrayList<>(names.size());
		for (String name : names)
		{
			Campaign campaign = byName.get(name);
			if (campaign == null)
			{
				LOG.warning(() -> "Remembered source '" + name
						+ "' is no longer available; skipping.");
			}
			else
			{
				resolved.add(campaign);
			}
		}
		return resolved;
	}

	/**
	 * Supplies the combo's game-mode choices. The combo's value is bound to the
	 * model in {@link #setModel}; selection changes flow through that binding, so
	 * there is no listener to install here.
	 *
	 * @param gameModes the game modes offered in the combo box
	 */
	public void setGameModeSource(ObservableList<GameMode> gameModes)
	{
		cmbGameMode.setItems(gameModes);
	}

	/**
	 * Resolves the last-used game mode saved under {@link #PROP_SELECTED_GAME}
	 * against the combo's current items, falling back to the first item. Requires
	 * {@link #setGameModeSource} to have populated the items first.
	 *
	 * @return the remembered or first available mode, or null when no modes are available
	 */
	private GameMode resolveDefaultGameMode()
	{
		Optional<String> savedName = Optional.ofNullable(CONTEXT.getProperty(PROP_SELECTED_GAME, null));
		return savedName
				.flatMap(name -> cmbGameMode.getItems().stream()
						.filter(g -> name.equals(g.getName()))
						.findFirst())
				.map(saved -> {
					LOG.fine(() -> "Restored saved GameMode: " + saved.getDisplayName());
					return saved;
				})
				.orElseGet(() -> cmbGameMode.getItems().isEmpty() ? null : cmbGameMode.getItems().getFirst());
	}

	/**
	 * Builds a collapsed Publisher → Setting → Campaign tree from the supplied
	 * campaigns. Campaigns without a CAMPAIGN_SETTING attach as direct
	 * publisher children; those with a setting are grouped under a setting node.
	 * Package-private for unit testing.
	 *
	 * @param campaigns the campaigns to group
	 * @return the root of the publisher and setting hierarchy
	 */
	static TreeItem<SourceTreeNode> buildTree(List<Campaign> campaigns)
	{
		return buildTree(campaigns, false);
	}

	/**
	 * Groups campaigns with expanded folders for search results or the selected-source list.
	 *
	 * @param campaigns the campaigns to group
	 * @param expanded whether publisher and setting groups initially show their children
	 * @return the root of the publisher and setting hierarchy
	 */
	static TreeItem<SourceTreeNode> buildTree(List<Campaign> campaigns, boolean expanded)
	{
		var fallbackPublisher = LanguageBundle.getString("in_other");

		Map<String, List<Campaign>> byPublisher = campaigns.stream()
				.collect(Collectors.groupingBy(c -> Optional.ofNullable(c.get(StringKey.DATA_PRODUCER))
						.orElse(fallbackPublisher), Collectors.toList()));

		var root = new TreeItem<SourceTreeNode>();
		byPublisher.entrySet().stream()
				.sorted(Map.Entry.comparingByKey(String.CASE_INSENSITIVE_ORDER))
				.forEach(pubEntry -> root.getChildren().add(
						buildPublisherNode(pubEntry.getKey(), pubEntry.getValue(), expanded)));
		return root;
	}

	/**
	 * Groups a publisher's campaigns into settings followed by directly listed books.
	 *
	 * @param publisher the publisher's display label
	 * @param children the campaigns belonging to the publisher
	 * @param expanded whether the publisher and its settings initially show their children
	 * @return a publisher node with alphabetically sorted groups and books
	 */
	private static TreeItem<SourceTreeNode> buildPublisherNode(String publisher, List<Campaign> children,
			boolean expanded)
	{
		var node = new TreeItem<SourceTreeNode>(new SourceTreeNode.Publisher(publisher));
		node.setExpanded(expanded);

		// Campaigns within a publisher group either have a setting (folder) or
		// not (direct child). Settings are alphabetized; direct campaigns sort
		// after their setting siblings, both groups by display name.
		Map<Optional<String>, List<Campaign>> bySetting = children.stream()
				.collect(Collectors.groupingBy(c -> Optional.ofNullable(c.get(StringKey.CAMPAIGN_SETTING)),
						Collectors.toList()));

		bySetting.entrySet().stream()
				.filter(e -> e.getKey().isPresent())
				.sorted(Comparator.comparing(e -> e.getKey().get(), String.CASE_INSENSITIVE_ORDER))
				.forEach(e -> node.getChildren().add(
						buildSettingNode(publisher, e.getKey().get(), e.getValue(), expanded)));

		bySetting.getOrDefault(Optional.empty(), List.of()).stream()
				.sorted(Comparator.comparing(Campaign::getDisplayName, String.CASE_INSENSITIVE_ORDER))
				.forEach(c -> node.getChildren().add(new TreeItem<>(new SourceTreeNode.Leaf(c))));

		return node;
	}

	/**
	 * Builds a setting node with campaigns sorted by display name.
	 *
	 * @param publisher the publisher owning the setting
	 * @param setting the setting's display label
	 * @param children the campaigns belonging to the setting
	 * @param expanded whether the setting initially shows its campaigns
	 * @return the setting node and its campaign leaves
	 */
	private static TreeItem<SourceTreeNode> buildSettingNode(String publisher, String setting, List<Campaign> children,
			boolean expanded)
	{
		var node = new TreeItem<SourceTreeNode>(new SourceTreeNode.Setting(publisher, setting));
		node.setExpanded(expanded);
		children.stream()
				.sorted(Comparator.comparing(Campaign::getDisplayName, String.CASE_INSENSITIVE_ORDER))
				.forEach(c -> node.getChildren().add(new TreeItem<>(new SourceTreeNode.Leaf(c))));
		return node;
	}

	/** Creates combo-box cells displaying game-mode names. */
	private static class GameModeCellFactory implements Callback<ListView<GameMode>, ListCell<GameMode>>
	{
		/**
		 * Creates a cell that displays a game mode's display name.
		 *
		 * @param param the list view requesting the cell
		 * @return a reusable game-mode cell
		 */
		@Override
		public ListCell<GameMode> call(ListView<GameMode> param)
		{
			return new ListCell<>()
			{
				/**
				 * Displays the game-mode name or clears the recycled cell when empty.
				 *
				 * @param gameMode the mode to display, or null for no item
				 * @param empty whether the cell has no item to display
				 */
				@Override
				public void updateItem(GameMode gameMode, boolean empty)
				{
					super.updateItem(gameMode, empty);
					if (empty || gameMode == null)
					{
						setText(null);
						setGraphic(null);
					}
					else
					{
						setText(gameMode.getDisplayName());
					}
				}
			};
		}
	}
}
