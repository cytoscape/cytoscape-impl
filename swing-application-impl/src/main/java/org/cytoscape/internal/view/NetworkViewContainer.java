package org.cytoscape.internal.view;

import static javax.swing.GroupLayout.DEFAULT_SIZE;
import static javax.swing.GroupLayout.PREFERRED_SIZE;
import static javax.swing.GroupLayout.Alignment.CENTER;
import static javax.swing.GroupLayout.Alignment.LEADING;
import static javax.swing.GroupLayout.Alignment.TRAILING;
import static javax.swing.LayoutStyle.ComponentPlacement.RELATED;
import static org.cytoscape.internal.view.util.ViewUtil.styleToolBarButton;
import static org.cytoscape.util.swing.IconManager.ICON_CHECK_SQUARE;
import static org.cytoscape.util.swing.IconManager.ICON_CIRCLE;
import static org.cytoscape.util.swing.IconManager.ICON_CROSSHAIRS;
import static org.cytoscape.util.swing.IconManager.ICON_EXTERNAL_LINK_SQUARE;
import static org.cytoscape.util.swing.IconManager.ICON_EYE_SLASH;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.LayoutManager;
import java.awt.Point;
import java.awt.event.ActionEvent;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.MouseEvent;
import java.awt.event.ActionListener;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;

import javax.swing.BorderFactory;
import javax.swing.GroupLayout;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JRootPane;
import javax.swing.JSeparator;
import javax.swing.JTextField;
import javax.swing.JToggleButton;
import javax.swing.JToolTip;
import javax.swing.SwingConstants;
import javax.swing.Timer;
import javax.swing.UIManager;

import org.cytoscape.internal.model.SelectionMode;
import org.cytoscape.internal.util.IconUtil;
import org.cytoscape.internal.util.SimpleToolBarToggleButton;
import org.cytoscape.internal.util.Util;
import org.cytoscape.internal.view.util.CyToolBar;
import org.cytoscape.internal.view.util.ExportSize;
import org.cytoscape.internal.view.util.ViewUtil;
import org.cytoscape.model.CyNetwork;
import org.cytoscape.service.util.CyServiceRegistrar;
import org.cytoscape.util.swing.CyToolTip;
import org.cytoscape.util.swing.IconManager;
import org.cytoscape.util.swing.LookAndFeelUtil;
import org.cytoscape.view.model.CyNetworkView;
import org.cytoscape.view.model.VisualLexicon;
import org.cytoscape.view.model.VisualProperty;
import org.cytoscape.view.presentation.RenderingEngine;
import org.cytoscape.view.presentation.RenderingEngineFactory;
import org.cytoscape.view.presentation.property.BasicVisualLexicon;

/*
 * #%L
 * Cytoscape Swing Application Impl (swing-application-impl)
 * $Id:$
 * $HeadURL:$
 * %%
 * Copyright (C) 2006 - 2026 The Cytoscape Consortium
 * %%
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Lesser General Public License as 
 * published by the Free Software Foundation, either version 2.1 of the 
 * License, or (at your option) any later version.
 * 
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Lesser Public License for more details.
 * 
 * You should have received a copy of the GNU General Lesser Public 
 * License along with this program.  If not, see
 * <http://www.gnu.org/licenses/lgpl-2.1.html>.
 * #L%
 */

@SuppressWarnings("serial")
public class NetworkViewContainer extends SimpleRootPaneContainer {
	
	private final CyNetworkView networkView;
	private final RenderingEngine<CyNetwork> renderingEngine;
	private final RenderingEngineFactory<CyNetwork> thumbnailEngineFactory;
	private final VisualLexicon lexicon;

	private VisRootPaneContainer visualizationContainer;
	
	private JPanel toolBar;
	
	private JButton detachViewButton;
	private JButton reattachViewButton;
	private JButton exportButton;
	private JLabel exportSizeLabel;
	private JLabel currentLabel;
	private JLabel viewTitleLabel;
	private JTextField viewTitleTextField;
	private Set<SelectionModeButton> selectionModeButtons = new LinkedHashSet<>();
	private JPanel selectionModePanel;
	private JPanel infoPanel;
	private JLabel selectionIconLabel;
	private JLabel hiddenIconLabel;
	private JLabel nodeSelectionLabel;
	private JLabel edgeSelectionLabel;
	private JLabel nodeHiddenLabel;
	private JLabel edgeHiddenLabel;
	private JToggleButton graphicsDetailButton;
	private JToggleButton birdsEyeViewButton;
	private BirdsEyeViewPanel birdsEyeViewPanel;
	private final GridViewTogglePanel gridViewTogglePanel;
	
	final JSeparator sep1 = ViewUtil.createToolBarSeparator();
	final JSeparator sep2 = ViewUtil.createToolBarSeparator();
	final JSeparator sep3 = ViewUtil.createToolBarSeparator();
	final JSeparator sep4 = ViewUtil.createToolBarSeparator();
	final JSeparator sep5 = ViewUtil.createToolBarSeparator();
	final JSeparator sep6 = ViewUtil.createToolBarSeparator();
	
    private boolean detached;
    private boolean comparing;
    private boolean current;
    
    private Timer resizeTimer;
	
	private final CyServiceRegistrar serviceRegistrar;

	public NetworkViewContainer(
			CyNetworkView networkView,
			boolean current,
			RenderingEngineFactory<CyNetwork> engineFactory,
			RenderingEngineFactory<CyNetwork> thumbnailFactory, 
			GridViewToggleModel gridViewToggleModel,
			CyServiceRegistrar serviceRegistrar
	) {
		this.networkView = networkView;
		this.lexicon = engineFactory.getVisualLexicon();
		this.current = current;
		this.gridViewTogglePanel = new GridViewTogglePanel(gridViewToggleModel, serviceRegistrar);
		this.serviceRegistrar = serviceRegistrar;
		
		setName(ViewUtil.createUniqueKey(networkView));
		init();
		
		renderingEngine = engineFactory.createRenderingEngine(getVisualizationContainer(), networkView);
		thumbnailEngineFactory = thumbnailFactory;
	}
	
	public boolean isDetached() {
		return detached;
	}
	
	public void setDetached(boolean detached) {
		this.detached = detached;
		
		if (detached)
			this.comparing = false;
	}
	
	public boolean isComparing() {
		return comparing;
	}
	
	public void setComparing(boolean comparing) {
		if (this.comparing == comparing)
			return;
	
		this.comparing = comparing;
		
		if (comparing) {
			this.detached = false;
			
			// Hide Navigator when starting Compare Mode
			hideBirdsEyePanel();
		}
	}
	
	public void hideBirdsEyePanel() {
		if (getBirdsEyeViewPanel().isVisible())
			getBirdsEyeViewButton().doClick();
	}
	
	public boolean isCurrent() {
		return current;
	}
	
	public void setCurrent(boolean newValue) {
		if (current != newValue) {
			boolean oldValue = current;
			current = newValue;
			
			updateCurrentLabel();
			firePropertyChange("current", oldValue, newValue);
		}
	}
	
	public void update(boolean updateSelectionInfo, boolean updateHiddenInfo) {
		getVisualizationContainer().repaint();
		updateTollBar(updateSelectionInfo, updateHiddenInfo);
		
		if (isVisible() && getBirdsEyeViewPanel().isVisible())
			updateBirdsEyeViewPanel();
	}
	
	protected void updateTollBar(boolean updateSelectionInfo, boolean updateHiddenInfo) {
		gridViewTogglePanel.setVisible(!isDetached() && !isComparing());
		getDetachViewButton().setVisible(!isDetached() && !isComparing());
		getReattachViewButton().setVisible(isDetached());
		getExportButton().setVisible(!isComparing());
		getExportSizeLabel().setVisible(!isComparing());
		updateExportSize();
		getGraphicsDetailButton().setVisible(
				!isComparing() && 
						Util.isVisualPropertySupported("NETWORK_FORCE_HIGH_DETAIL", CyNetwork.class, networkView,
								serviceRegistrar)
		);
		getSelectionModePanel().setVisible(!isComparing() && !selectionModeButtons.isEmpty());
		getInfoPanel().setVisible(!isComparing());
		getCurrentLabel().setVisible(isComparing());
		
		var view = getNetworkView();
		getViewTitleLabel().setText(view != null ? ViewUtil.getTitle(view) : "");
		getViewTitleLabel().setToolTipText(view != null ? ViewUtil.getTitle(view) : null);
		
		ViewUtil.updateToolBarStyle(getGraphicsDetailButton());
		
		if (getSelectionModePanel().isVisible())
			updateSelectionModePanel();
		
		if (updateSelectionInfo)
			updateSelectionInfo();
		if (updateHiddenInfo)
			updateHiddenInfo();
		
		if (isComparing())
			updateCurrentLabel();
		
		if (getGraphicsDetailButton().isVisible())
			updateHighDetailButton();
		
		sanitizeToolBar();
		
		updateBirdsEyeButton();
		getToolBar().updateUI();
		updateBirdsEyeViewPanel();
	}
	
	private void updateHighDetailButton() {
		boolean hd = Boolean.TRUE.equals(
				Util.getVisualProperty("NETWORK_FORCE_HIGH_DETAIL", CyNetwork.class, networkView, serviceRegistrar));
		getGraphicsDetailButton().setSelected(hd);
	}
	
	private void updateSelectionModePanel() {
		selectionModeButtons.forEach(btn -> {
			boolean selected = networkView.getVisualProperty(btn.getVisualProperty());
			btn.setSelected(selected);
		});
	}
	
	protected void updateSelectionInfo() {
		var view = getNetworkView();
		
		if (getInfoPanel().isVisible() && !Util.isDisposed(view)) {
			int sn = view.getModel().getDefaultNodeTable().countMatchingRows(CyNetwork.SELECTED, Boolean.TRUE);
			int se = view.getModel().getDefaultEdgeTable().countMatchingRows(CyNetwork.SELECTED, Boolean.TRUE);
			getNodeSelectionLabel().setText("" + sn);
			getEdgeSelectionLabel().setText("" + se);
			
			var sTooltip = createInfoToolTipText(sn, se, "selected");
			getSelectionIconLabel().setToolTipText(sTooltip);
			getNodeSelectionLabel().setToolTipText(sTooltip);
		}
	}

	protected void updateHiddenInfo() {
		var view = getNetworkView();
		// MKTODO This is kind of a hack, these keys are defined in DingNetworkViewFactory, 
		// I don't want to make them API (in CyNetworkViewConfig) so I just hard-code them here.
		var HIDDEN_NODES = "HIDDEN_NODES";
		var HIDDEN_EDGES = "HIDDEN_EDGES";
		
		if (getInfoPanel().isVisible() && !Util.isDisposed(view)) {
			
			final int hn;
			final int he;
			
			if (view.supportsSnapshots()) {
				var snapshot = view.createSnapshot();
				
				if (snapshot != null && snapshot.isTrackedNodeKey(HIDDEN_NODES) && snapshot.isTrackedEdgeKey(HIDDEN_EDGES)) {
					// fast
					hn = snapshot.getTrackedNodeCount(HIDDEN_NODES);
					he = snapshot.getTrackedEdgeCount(HIDDEN_EDGES);
				} else {
					// slow
					hn = ViewUtil.getHiddenNodeCount(view);
					he = ViewUtil.getHiddenEdgeCount(view);
				}
			} else {
				// slow
				hn = ViewUtil.getHiddenNodeCount(view);
				he = ViewUtil.getHiddenEdgeCount(view);
			}
			
			getNodeHiddenLabel().setText("" + hn);
			getEdgeHiddenLabel().setText("" + he);
			
			var hTooltip = createInfoToolTipText(hn, he, "hidden");
			getHiddenIconLabel().setToolTipText(hTooltip);
			getNodeHiddenLabel().setToolTipText(hTooltip);
		}
	}
	
	protected void updateCurrentLabel() {
		getCurrentLabel().setForeground(isCurrent() ? UIManager.getColor("Focus.color") : new Color(0, 0, 0, 0));
		getCurrentLabel().setToolTipText(isCurrent() ? "Current Network" : null);
	}
	
	private void updateBirdsEyeButton() {
		boolean bevVisible = getBirdsEyeViewPanel().isVisible();
		getBirdsEyeViewButton().setToolTipText((bevVisible ? "Hide" : "Show") + " Navigator");
		ViewUtil.updateToolBarStyle(getBirdsEyeViewButton());
	}
	
	private void updateBirdsEyeViewPanel() {
		int cw = getVisualizationContainer().getWidth();
		int ch = getVisualizationContainer().getHeight();
		
		if (cw > 0 && ch > 0) {
			int w = Math.min(200, cw);
			int h = Math.min(200, ch);
			
			if (w > 0 && h > 0) {
				int x = cw - w;
				int y = ch - h;
				getBirdsEyeViewPanel().setBounds(x, y, w, h);
				getBirdsEyeViewPanel().update();
			}
		}
	}
	
	void updateViewSize() {
		if (isVisible() && getBirdsEyeViewPanel().isVisible())
			updateBirdsEyeViewPanel();
		
		resizeTimer.stop();
		resizeTimer.setInitialDelay(100);
		resizeTimer.start();
	}
	
	void dispose() {
		getRootPane().getLayeredPane().removeAll();
		getRootPane().getContentPane().removeAll();
		
		getBirdsEyeViewPanel().dispose();
		gridViewTogglePanel.dispose();
	}
	
	private void init() {
		setFocusable(true);
		setRequestFocusEnabled(true);
		
		createSelectionModeButtons();
		
		var glassPane = new JPanel(null);
		getRootPane().setGlassPane(glassPane);
		glassPane.setOpaque(false);
		glassPane.setVisible(true);
		
		getContentPane().setLayout(new BorderLayout());
		getContentPane().add(getVisualizationContainer(), BorderLayout.CENTER);
		getContentPane().add(getToolBar(), BorderLayout.SOUTH);
		
		updateTollBar(true, true);
		updateBirdsEyeViewPanel();
		
		glassPane.add(getBirdsEyeViewPanel());
		
		resizeTimer = new Timer(0, new ResizeActionListener());
		resizeTimer.setRepeats(false);
		resizeTimer.setCoalesce(true);
		resizeTimer.start();
	}
	
	@SuppressWarnings("unchecked")
	private void createSelectionModeButtons() {
		for (var mode : SelectionMode.values()) {
			final var vp = lexicon.lookup(CyNetwork.class, mode.getPropertyId());
			
			if (vp != null && lexicon.isSupported(vp)) {
				var range = vp.getRange();
				
				if (range != null && range.getType() != Boolean.class)
					continue;
				
				var btn = new SelectionModeButton((VisualProperty<Boolean>) vp, mode);
				selectionModeButtons.add(btn);
				
				btn.addActionListener(evt -> {
					boolean selected = btn.isSelected();
					// use batch() to avoid setting dirty flag which causes redraw
					networkView.batch(nv -> nv.setLockedValue(vp, selected), false);
				});
			}
		}
	}

	protected RenderingEngine<CyNetwork> getRenderingEngine() {
		return renderingEngine;
	}
	
	protected RenderingEngineFactory<CyNetwork> getThumbnailEngineFactory() {
		return thumbnailEngineFactory;
	}
	
	protected CyNetworkView getNetworkView() {
		return networkView;
	}
	
	protected VisRootPaneContainer getVisualizationContainer() {
		if (visualizationContainer == null) {
			visualizationContainer = new VisRootPaneContainer();
		}
		
		return visualizationContainer;
	}
	
	JPanel getToolBar() {
		if (toolBar == null) {
			toolBar = new JPanel();
			toolBar.setBorder(BorderFactory.createMatteBorder(1, 0, 0, 0, UIManager.getColor("Separator.foreground")));
			
			var layout = new GroupLayout(toolBar);
			toolBar.setLayout(layout);
			layout.setAutoCreateContainerGaps(false);
			layout.setAutoCreateGaps(false);
			
			layout.setHorizontalGroup(layout.createSequentialGroup()
					.addContainerGap()
					.addComponent(gridViewTogglePanel, PREFERRED_SIZE, DEFAULT_SIZE, PREFERRED_SIZE)
					.addPreferredGap(RELATED)
					.addComponent(sep1, PREFERRED_SIZE, DEFAULT_SIZE, PREFERRED_SIZE)
					.addPreferredGap(RELATED)
					.addComponent(getDetachViewButton(), PREFERRED_SIZE, DEFAULT_SIZE, PREFERRED_SIZE)
					.addPreferredGap(RELATED)
					.addComponent(getReattachViewButton(), PREFERRED_SIZE, DEFAULT_SIZE, PREFERRED_SIZE)
					.addPreferredGap(RELATED)
					.addComponent(sep2, PREFERRED_SIZE, DEFAULT_SIZE, PREFERRED_SIZE)
					.addPreferredGap(RELATED)
					.addComponent(getCurrentLabel(), PREFERRED_SIZE, DEFAULT_SIZE, PREFERRED_SIZE)
					.addPreferredGap(RELATED)
					.addComponent(getViewTitleLabel())
					.addComponent(getViewTitleTextField(), 100, 260, 320)
					.addGap(0, 10, Short.MAX_VALUE)
					.addComponent(sep3, PREFERRED_SIZE, DEFAULT_SIZE, PREFERRED_SIZE)
					.addPreferredGap(RELATED)
					.addComponent(getExportButton(),PREFERRED_SIZE, DEFAULT_SIZE, PREFERRED_SIZE)
					.addPreferredGap(RELATED)
					.addComponent(getExportSizeLabel(), PREFERRED_SIZE, DEFAULT_SIZE, PREFERRED_SIZE)
					.addPreferredGap(RELATED)
					.addComponent(sep4, PREFERRED_SIZE, DEFAULT_SIZE, PREFERRED_SIZE)
					.addPreferredGap(RELATED)
					.addComponent(getGraphicsDetailButton(),PREFERRED_SIZE, DEFAULT_SIZE, PREFERRED_SIZE)
					.addPreferredGap(RELATED)
					.addComponent(getSelectionModePanel(), PREFERRED_SIZE, DEFAULT_SIZE, PREFERRED_SIZE)
					.addPreferredGap(RELATED)
					.addComponent(sep5, PREFERRED_SIZE, DEFAULT_SIZE, PREFERRED_SIZE)
					.addPreferredGap(RELATED)
					.addComponent(getInfoPanel(), PREFERRED_SIZE, DEFAULT_SIZE, PREFERRED_SIZE)
					.addPreferredGap(RELATED)
					.addComponent(sep6, PREFERRED_SIZE, DEFAULT_SIZE, PREFERRED_SIZE)
					.addPreferredGap(RELATED)
					.addComponent(getBirdsEyeViewButton(), PREFERRED_SIZE, DEFAULT_SIZE, PREFERRED_SIZE)
					.addContainerGap()
			);
			layout.setVerticalGroup(layout.createSequentialGroup()
					.addGap(1)
					.addGroup(layout.createParallelGroup(CENTER, false)
							.addComponent(gridViewTogglePanel, PREFERRED_SIZE, DEFAULT_SIZE, PREFERRED_SIZE)
							.addComponent(sep1, DEFAULT_SIZE, DEFAULT_SIZE, Short.MAX_VALUE)
							.addComponent(getDetachViewButton(), PREFERRED_SIZE, DEFAULT_SIZE, PREFERRED_SIZE)
							.addComponent(getReattachViewButton(), PREFERRED_SIZE, DEFAULT_SIZE, PREFERRED_SIZE)
							.addComponent(sep2, DEFAULT_SIZE, DEFAULT_SIZE, Short.MAX_VALUE)
							.addComponent(getCurrentLabel(), PREFERRED_SIZE, DEFAULT_SIZE, PREFERRED_SIZE)
							.addComponent(getViewTitleLabel(), PREFERRED_SIZE, DEFAULT_SIZE, PREFERRED_SIZE)
							.addComponent(getViewTitleTextField(), PREFERRED_SIZE, DEFAULT_SIZE, PREFERRED_SIZE)
							.addComponent(sep3, DEFAULT_SIZE, DEFAULT_SIZE, Short.MAX_VALUE)
							.addComponent(getExportButton(),PREFERRED_SIZE, DEFAULT_SIZE, PREFERRED_SIZE)
							.addComponent(getExportSizeLabel(), PREFERRED_SIZE, DEFAULT_SIZE, PREFERRED_SIZE)
							.addComponent(sep4, DEFAULT_SIZE, DEFAULT_SIZE, Short.MAX_VALUE)
							.addComponent(getGraphicsDetailButton(), PREFERRED_SIZE, DEFAULT_SIZE, PREFERRED_SIZE)
							.addComponent(getSelectionModePanel(), PREFERRED_SIZE, DEFAULT_SIZE, PREFERRED_SIZE)
							.addComponent(sep5, DEFAULT_SIZE, DEFAULT_SIZE, Short.MAX_VALUE)
							.addComponent(getInfoPanel(), PREFERRED_SIZE, DEFAULT_SIZE, PREFERRED_SIZE)
							.addComponent(sep6, DEFAULT_SIZE, DEFAULT_SIZE, Short.MAX_VALUE)
							.addComponent(getBirdsEyeViewButton(), PREFERRED_SIZE, DEFAULT_SIZE, PREFERRED_SIZE)
					)
					.addGap(1)
			);
			
			Set<JComponent> allButtons = new HashSet<>(selectionModeButtons);
			allButtons.add(getDetachViewButton());
			allButtons.add(getReattachViewButton());
			allButtons.add(getExportButton());
			allButtons.add(getGraphicsDetailButton());
			allButtons.add(getBirdsEyeViewButton());
			LookAndFeelUtil.equalizeSize(allButtons.toArray(new JComponent[allButtons.size()]));
		}
		
		return toolBar;
	}
	
	JButton getDetachViewButton() {
		if (detachViewButton == null) {
			detachViewButton = new JButton(ICON_EXTERNAL_LINK_SQUARE);
			detachViewButton.setToolTipText("Detach View");
			styleToolBarButton(detachViewButton, serviceRegistrar.getService(IconManager.class).getIconFont(22.0f));
		}
		
		return detachViewButton;
	}
	
	JButton getReattachViewButton() {
		if (reattachViewButton == null) {
			reattachViewButton = new JButton(IconUtil.PIN);
			reattachViewButton.setToolTipText("Reattach View");
			styleToolBarButton(reattachViewButton,
					serviceRegistrar.getService(IconManager.class).getIconFont(IconUtil.CY_FONT_NAME, 16.0f));
		}
		
		return reattachViewButton;
	}
	
	JButton getExportButton() {
		if (exportButton == null) {
			exportButton = new JButton(IconUtil.FILE_EXPORT);
			exportButton.setToolTipText("Export to File...");
			styleToolBarButton(exportButton,
					serviceRegistrar.getService(IconManager.class).getIconFont(IconUtil.CY_FONT_NAME, 22.0f));
		}
		
		return exportButton;
	}
	
	/**
	 * How big the view comes out when exported, to help size networks for figures (CYTOSCAPE-12890).
	 */
	JLabel getExportSizeLabel() {
		if (exportSizeLabel == null) {
			exportSizeLabel = new JLabel();
			exportSizeLabel.setFont(exportSizeLabel.getFont().deriveFont(LookAndFeelUtil.getSmallFontSize()));
			exportSizeLabel.setForeground(UIManager.getColor("Label.infoForeground"));

			// The size follows the window
			getVisualizationContainer().addComponentListener(new ComponentAdapter() {
				@Override
				public void componentResized(ComponentEvent e) {
					updateExportSize();
				}
			});
		}

		return exportSizeLabel;
	}

	private void updateExportSize() {
		var view = getNetworkView();

		if (view == null || Util.isDisposed(view))
			return;

		var width = view.getVisualProperty(BasicVisualLexicon.NETWORK_WIDTH);
		var height = view.getVisualProperty(BasicVisualLexicon.NETWORK_HEIGHT);
		var zoom = view.getVisualProperty(BasicVisualLexicon.NETWORK_SCALE_FACTOR);

		if (width == null || height == null || zoom == null)
			return;

		var size = ExportSize.of(width, height, zoom);
		getExportSizeLabel().setText(size.getLabel(ExportSize.usesInches(Locale.getDefault())));
		getExportSizeLabel().setToolTipText(size.getToolTip());
	}

	JLabel getCurrentLabel() {
		if (currentLabel == null) {
			currentLabel = new JLabel(ICON_CIRCLE); // Just to get the preferred size with the icon font
			currentLabel.setFont(serviceRegistrar.getService(IconManager.class).getIconFont(10.0f));
			currentLabel.setMinimumSize(currentLabel.getPreferredSize());
			currentLabel.setMaximumSize(currentLabel.getPreferredSize());
			currentLabel.setSize(currentLabel.getPreferredSize());
			currentLabel.setForeground(UIManager.getColor("Focus.color"));
		}
		
		return currentLabel;
	}
	
	JLabel getViewTitleLabel() {
		if (viewTitleLabel == null) {
			viewTitleLabel = new JLabel();
//			viewTitleLabel.setToolTipText("Click to change the title...");
			viewTitleLabel.setFont(viewTitleLabel.getFont().deriveFont(LookAndFeelUtil.getSmallFontSize()));
			viewTitleLabel.setMinimumSize(new Dimension(viewTitleLabel.getPreferredSize().width,
					getViewTitleTextField().getPreferredSize().height));
// TODO Uncomment when multiple views support is enabled
//			viewTitleLabel.addMouseListener(new MouseAdapter() {
//				@Override
//				public void mouseClicked(MouseEvent e) {
//					showViewTitleEditor();
//				}
//			});
//			viewTitleLabel.setCursor(new Cursor(Cursor.TEXT_CURSOR));
		}
		
		return viewTitleLabel;
	}
	
	JTextField getViewTitleTextField() {
		if (viewTitleTextField == null) {
			viewTitleTextField = new JTextField();
			viewTitleTextField.putClientProperty("JComponent.sizeVariant", "mini"); // Aqua (Mac OS X) only
			viewTitleTextField.setVisible(false);
		}
		
		return viewTitleTextField;
	}
	
	private JPanel getSelectionModePanel() {
		if (selectionModePanel == null) {
			selectionModePanel = new JPanel();
			
			if (LookAndFeelUtil.isAquaLAF())
				selectionModePanel.setOpaque(false);
			
			if (selectionModeButtons.isEmpty()) {
				selectionModePanel.setPreferredSize(new Dimension());
				selectionModePanel.setVisible(false);
			} else {
				var layout = new GroupLayout(selectionModePanel);
				selectionModePanel.setLayout(layout);
				layout.setAutoCreateContainerGaps(false);
				layout.setAutoCreateGaps(false);
				
				var hGroup = layout.createSequentialGroup();
				var vGroup = layout.createParallelGroup(CENTER, false);
				layout.setHorizontalGroup(hGroup);
				layout.setVerticalGroup(vGroup);
			
				selectionModeButtons.forEach(btn -> {
					hGroup.addComponent(btn, PREFERRED_SIZE, DEFAULT_SIZE, PREFERRED_SIZE);
					vGroup.addComponent(btn, PREFERRED_SIZE, DEFAULT_SIZE, PREFERRED_SIZE);
				});
			}
		}
		
		return selectionModePanel;
	}
	
	private JPanel getInfoPanel() {
		if (infoPanel == null) {
			infoPanel = new JPanel();
			
			if (LookAndFeelUtil.isAquaLAF())
				infoPanel.setOpaque(false);
			
			var sep = ViewUtil.createToolBarSeparator();
			
			LookAndFeelUtil.equalizeSize(getSelectionIconLabel(), getHiddenIconLabel());
			final int lw = 50; // Preferred label width
			final int gap = 4;
			
			var layout = new GroupLayout(infoPanel);
			infoPanel.setLayout(layout);
			layout.setAutoCreateContainerGaps(false);
			layout.setAutoCreateGaps(false);
			
			layout.setHorizontalGroup(layout.createSequentialGroup()
					.addComponent(getSelectionIconLabel(), PREFERRED_SIZE, DEFAULT_SIZE, PREFERRED_SIZE)
					.addGap(gap)
					.addGroup(layout.createParallelGroup(TRAILING, true)
							.addComponent(getNodeSelectionLabel(), lw, lw, Short.MAX_VALUE)
							.addComponent(getEdgeSelectionLabel(), lw, lw, Short.MAX_VALUE)
					)
					.addGap(gap)
					.addComponent(sep, PREFERRED_SIZE, DEFAULT_SIZE, PREFERRED_SIZE)
					.addGap(gap)
					.addComponent(getHiddenIconLabel(), PREFERRED_SIZE, DEFAULT_SIZE, PREFERRED_SIZE)
					.addGap(gap)
					.addGroup(layout.createParallelGroup(TRAILING, true)
							.addComponent(getNodeHiddenLabel(), lw, lw, Short.MAX_VALUE)
							.addComponent(getEdgeHiddenLabel(), lw, lw, Short.MAX_VALUE)
					)
			);
			layout.setVerticalGroup(layout.createParallelGroup(LEADING, false)
					.addComponent(getSelectionIconLabel(), PREFERRED_SIZE, DEFAULT_SIZE, PREFERRED_SIZE)
					.addGroup(layout.createSequentialGroup()
							.addComponent(getNodeSelectionLabel(), DEFAULT_SIZE, DEFAULT_SIZE, Short.MAX_VALUE)
							.addComponent(getEdgeSelectionLabel(), DEFAULT_SIZE, DEFAULT_SIZE, Short.MAX_VALUE)
					)
					.addGroup(layout.createSequentialGroup()
							.addGap(gap)
							.addComponent(sep, DEFAULT_SIZE, DEFAULT_SIZE, Short.MAX_VALUE)
							.addGap(gap)
					)
					.addComponent(getHiddenIconLabel(), PREFERRED_SIZE, DEFAULT_SIZE, PREFERRED_SIZE)
					.addGroup(layout.createSequentialGroup()
							.addComponent(getNodeHiddenLabel(), DEFAULT_SIZE, DEFAULT_SIZE, Short.MAX_VALUE)
							.addComponent(getEdgeHiddenLabel(), DEFAULT_SIZE, DEFAULT_SIZE, Short.MAX_VALUE)
					)
			);
		}
		
		return infoPanel;
	}
	
	private JLabel getSelectionIconLabel() {
		if (selectionIconLabel == null) {
			selectionIconLabel = new JLabel(ICON_CHECK_SQUARE);
			selectionIconLabel.setFont(serviceRegistrar.getService(IconManager.class).getIconFont(10.0f));
			selectionIconLabel.setForeground(UIManager.getColor("Label.infoForeground"));
		}
		
		return selectionIconLabel;
	}
	
	private JLabel getHiddenIconLabel() {
		if (hiddenIconLabel == null) {
			hiddenIconLabel = new JLabel(ICON_EYE_SLASH);
			hiddenIconLabel.setFont(serviceRegistrar.getService(IconManager.class).getIconFont(12.0f));
			hiddenIconLabel.setForeground(UIManager.getColor("Label.infoForeground"));
		}
		
		return hiddenIconLabel;
	}
	
	private JLabel getNodeSelectionLabel() {
		if (nodeSelectionLabel == null) {
			nodeSelectionLabel = new JLabel();
			nodeSelectionLabel.setHorizontalAlignment(SwingConstants.RIGHT);
			nodeSelectionLabel.setFont(nodeSelectionLabel.getFont().deriveFont(LookAndFeelUtil.getSmallFontSize()));
			nodeSelectionLabel.setForeground(UIManager.getColor("Label.infoForeground"));
		}
		
		return nodeSelectionLabel;
	}
	
	private JLabel getEdgeSelectionLabel() {
		if (edgeSelectionLabel == null) {
			edgeSelectionLabel = new JLabel();
			edgeSelectionLabel.setHorizontalAlignment(SwingConstants.RIGHT);
			edgeSelectionLabel.setFont(edgeSelectionLabel.getFont().deriveFont(LookAndFeelUtil.getSmallFontSize()));
			edgeSelectionLabel.setForeground(UIManager.getColor("Label.infoForeground"));
		}
		
		return edgeSelectionLabel;
	}
	
	private JLabel getNodeHiddenLabel() {
		if (nodeHiddenLabel == null) {
			nodeHiddenLabel = new JLabel();
			nodeHiddenLabel.setHorizontalAlignment(SwingConstants.RIGHT);
			nodeHiddenLabel.setFont(nodeHiddenLabel.getFont().deriveFont(LookAndFeelUtil.getSmallFontSize()));
			nodeHiddenLabel.setForeground(UIManager.getColor("Label.infoForeground"));
		}
		
		return nodeHiddenLabel;
	}
	
	private JLabel getEdgeHiddenLabel() {
		if (edgeHiddenLabel == null) {
			edgeHiddenLabel = new JLabel();
			edgeHiddenLabel.setHorizontalAlignment(SwingConstants.RIGHT);
			edgeHiddenLabel.setFont(edgeHiddenLabel.getFont().deriveFont(LookAndFeelUtil.getSmallFontSize()));
			edgeHiddenLabel.setForeground(UIManager.getColor("Label.infoForeground"));
		}
		
		return edgeHiddenLabel;
	}
	
	JToggleButton getGraphicsDetailButton() {
		if (graphicsDetailButton == null) {
			graphicsDetailButton = new SimpleToolBarToggleButton(IconUtil.GD_LOW);
			graphicsDetailButton.setToolTipText("Always Show Graphics Details");
			styleToolBarButton(graphicsDetailButton,
					serviceRegistrar.getService(IconManager.class).getIconFont(IconUtil.CY_FONT_NAME, 20.0f));
			
			graphicsDetailButton.addActionListener(evt -> {
				Util.setLockedValue("NETWORK_FORCE_HIGH_DETAIL", CyNetwork.class, graphicsDetailButton.isSelected(),
						networkView, serviceRegistrar);
			});
			graphicsDetailButton.addItemListener(evt -> {
				getGraphicsDetailButton().setText(graphicsDetailButton.isSelected() ? IconUtil.GD_HIGH : IconUtil.GD_LOW);
			});
		}
		
		return graphicsDetailButton;
	}
	
	JToggleButton getBirdsEyeViewButton() {
		if (birdsEyeViewButton == null) {
			birdsEyeViewButton = new JToggleButton(ICON_CROSSHAIRS, getBirdsEyeViewPanel().isVisible());
			
			styleToolBarButton(birdsEyeViewButton, serviceRegistrar.getService(IconManager.class).getIconFont(20.0f));
			
			birdsEyeViewButton.addActionListener(evt -> {
				getBirdsEyeViewPanel().setVisible(!getBirdsEyeViewPanel().isVisible());
				updateBirdsEyeButton();
				
				if (getBirdsEyeViewPanel().isVisible())
					updateBirdsEyeViewPanel();
			});
		}
		
		return birdsEyeViewButton;
	}
	
	BirdsEyeViewPanel getBirdsEyeViewPanel() {
		if (birdsEyeViewPanel == null) {
			birdsEyeViewPanel = new BirdsEyeViewPanel(getNetworkView(), serviceRegistrar);
			birdsEyeViewPanel.setBorder(BorderFactory.createCompoundBorder(
					BorderFactory.createMatteBorder(1, 1, 0, 0, UIManager.getColor("Table.background")),
					BorderFactory.createMatteBorder(1, 1, 1, 1, UIManager.getColor("Focus.color"))
			));
			birdsEyeViewPanel.setFocusable(true);
			birdsEyeViewPanel.setRequestFocusEnabled(true);
			birdsEyeViewPanel.setVisible(false);
		}
		
		return birdsEyeViewPanel;
	}
	
	private void showViewTitleEditor() {
		getViewTitleTextField().setText(getViewTitleLabel().getText());
		getViewTitleLabel().setVisible(false);
		getViewTitleTextField().setVisible(true);
		getViewTitleTextField().requestFocusInWindow();
	}
	
	@Override
	public String toString() {
		return networkView.toString();
	}
	
	private static String createInfoToolTipText(int nodes, int edges, String adjective) {
		String tooltip = "<html>";
		
		if (nodes > 0 || edges > 0) {
			if (nodes > 0)
				tooltip += ( "<b>" + nodes + "</b> " + adjective + " node" + (nodes > 1 ? "s" : "") );
			if (edges > 0)
				tooltip += (
						(nodes > 0 ? "<br>" : "") + 
						"<b>" + edges + "</b> " + adjective + " edge" + (edges > 1 ? "s" : "")
				);
		} else {
			tooltip += "No " + adjective + " nodes or edges";
		}
		
		tooltip += "</html>";
		return tooltip;
	}
	
	/**
	 * Clear duplicate separators.
	 */
	public void sanitizeToolBar() {
		var toolBar = getToolBar();
		boolean hasSeparator = false;
		int visibleCount = 0;
		
		for (int i = 0; i < toolBar.getComponentCount(); i++) {
			var comp = toolBar.getComponent(i);
			
			if (comp instanceof JSeparator) {
				// Already has one separator? So hide this one.
				// Also hide if it's the first visible item.
				if (hasSeparator || visibleCount == 0 || isComparing()) {
					comp.setVisible(false);
				} else {
					comp.setVisible(true);
					hasSeparator = true;
				}
			} else if (comp.isVisible()) {
				hasSeparator = false;
			}
			
			if (comp.isVisible())
				visibleCount++;
		}
	}
	
	private class ResizeActionListener implements ActionListener {

		@Override
		public void actionPerformed(ActionEvent e) {
			boolean updated = false;
			var c = getVisualizationContainer().getContentPane();
			
			if (c.getWidth() > 0) {
				networkView.setVisualProperty(BasicVisualLexicon.NETWORK_WIDTH, (double) c.getWidth());
				updated = true;
			}
			
			if (c.getHeight() > 0) {
				networkView.setVisualProperty(BasicVisualLexicon.NETWORK_HEIGHT, (double) c.getHeight());
				updated = true;
			}
			
			if (updated)
				networkView.updateView();
			
			resizeTimer.stop();
		}
	}
	
	protected final class VisRootPaneContainer extends SimpleRootPaneContainer {
		
		@Override
		protected JRootPane createDefaultRootPane() {
			return new VisRootPane();
		}
	}
	
	private final class VisRootPane extends JRootPane {

		@Override
		protected LayoutManager createRootLayout() {
	        return new VisRootLayout();
	    }
		
		protected class VisRootLayout extends RootLayout {

			@Override
			public void layoutContainer(Container parent) {
				int w = contentPane != null ? contentPane.getWidth() : 0;
				int h = contentPane != null ? contentPane.getHeight() : 0;
				
				super.layoutContainer(parent);

				// If there are any changes to the content pane size after this layout manager updates the container,
				// then update the network view as well
				if (contentPane != null && (contentPane.getWidth() != w || contentPane.getHeight() != h))
					updateViewSize();
			}
		}
	}
	
	@SuppressWarnings("unused")
	private final class SelectionModeButton extends SimpleToolBarToggleButton {

		private static final int ICON_SIZE = 18;
		
		private final ImageIcon tipIcon;
		private final SelectionMode mode;
		private final VisualProperty<Boolean> visualProperty;

		public SelectionModeButton(VisualProperty<Boolean> vp, SelectionMode mode) {
			super("", networkView.getVisualProperty(vp));
			this.visualProperty = vp;
			this.mode = mode;
			
			// Icons
			var iconManager = serviceRegistrar.getService(IconManager.class);
			var iconFont = iconManager.getIconFont(IconUtil.CY_FONT_NAME, 20.0f);
			
			// Tool Tip
			var tipImgUrl = mode.getToolTipImage() == null ? null :
				Util.getURL(getClass().getResource(mode.getToolTipImage()).toString());
			tipIcon = tipImgUrl == null ? null : new ImageIcon(tipImgUrl);
			
			init();
		}
		
		@Override
		public JToolTip createToolTip() {
			return new CyToolTip(
					this,
					mode != null ? mode.getText() : null,
					mode != null ? mode.getToolTipText() : null,
					tipIcon
			);
		}
		
		@Override
		public Point getToolTipLocation(MouseEvent evt) {
			return CyToolBar.getToolTipLocation(this);
		}
		
		public SelectionMode getMode() {
			return mode;
		}
		
		public VisualProperty<Boolean> getVisualProperty() {
			return visualProperty;
		}
		
		private void init() {
			setText(mode.getIconText());
			setToolTipText(mode.getText());
			
			var iconManager = serviceRegistrar.getService(IconManager.class);
			var font = iconManager.getIconFont(IconUtil.CY_FONT_NAME, 20.0f);
			styleToolBarButton(this, font);
			
			update();
		}
	}
}
