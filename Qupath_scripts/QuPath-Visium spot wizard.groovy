/**
 * Script to help import Visium spot locations into QuPath for visualization on a whole slide image, and export the
 * data supplemented by further information (e.g. regarding spot locations relative to annotated tissue components,
 * or numbers of cells detected within each spot).
 *
 * The script is written for QuPath v0.2.
 * It may work with later versions (but may not).
 * It doesn't work with earlier versions.
 *
 * To run the script, drag it on top of QuPath and choose 'Run -> Run' from the script editor menu.
 *
 * The script has been written using some public documentation describing file formats, but has been tested only
 * on the limited data available during development. Bugs, misinterpretations or unsupported differences in files
 * generated elsewhere may well exist. In short, I've done my best - but if you choose to rely on this script for any
 * purpose, please take care and validate it yourself!
 *
 * Questions about QuPath can be posted at https://forum.image.sc/tag/qupath
 *
 * @author Pete Bankhead
 *
 *
 * MIT License
 *
 * Copyright (c) 2020 Peter Bankhead, The University of Edinburgh
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in all
 * copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
 * SOFTWARE.
 */



import javafx.geometry.Insets
import javafx.scene.Node
import javafx.scene.Scene
import javafx.scene.control.*
import javafx.scene.layout.*
import javafx.scene.paint.Color
import javafx.scene.shape.Circle
import javafx.stage.Stage
import org.bytedeco.javacpp.PointerScope
import org.bytedeco.opencv.global.opencv_calib3d
import org.bytedeco.opencv.opencv_core.Mat
import org.locationtech.jts.geom.Coordinate
import qupath.lib.analysis.DistanceTools
import qupath.lib.common.GeneralTools
import qupath.lib.gui.ActionTools
import qupath.lib.gui.commands.ProjectCommands
import qupath.lib.gui.dialogs.Dialogs
import qupath.lib.gui.tools.GuiTools
import qupath.lib.gui.tools.PaneTools
import qupath.lib.gui.viewer.tools.PathTool
import qupath.lib.gui.viewer.tools.PathTools
import qupath.lib.images.ImageData
import qupath.lib.images.servers.PixelCalibration
import qupath.lib.images.servers.RotatedImageServer.Rotation
import qupath.lib.images.servers.TransformedServerBuilder
import qupath.lib.objects.DefaultPathObjectComparator
import qupath.lib.objects.PathDetectionObject
import qupath.lib.objects.PathObject
import qupath.lib.objects.PathObjectFilter
import qupath.lib.objects.PathObjectTools
import qupath.lib.objects.PathObjects
import qupath.lib.objects.classes.PathClass
import qupath.lib.objects.classes.PathClassFactory
import qupath.lib.objects.hierarchy.PathObjectHierarchy
import qupath.lib.projects.Project
import qupath.lib.projects.Projects
import qupath.lib.regions.ImagePlane
import qupath.lib.regions.ImageRegion
import qupath.lib.regions.RegionRequest
import qupath.lib.roi.EllipseROI
import qupath.lib.roi.PolygonROI
import qupath.lib.roi.ROIs
import qupath.lib.roi.interfaces.ROI

import java.awt.geom.AffineTransform
import java.awt.geom.Point2D
import java.awt.image.BufferedImage
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.util.function.Function
import java.util.function.Predicate
import java.util.stream.Collectors

import static qupath.lib.gui.scripting.QPEx.*

boolean interactive = true

if (interactive)
    new SpotWizard().show()
else {
    println 'Non-interactive version not written! But you can call methods in the Tasks class if needed.'
}

/**
 * Class to create the wizard GUI to guide the user through the workflow.
 */
class SpotWizard {

    private String title
    private Accordion accordion = new Accordion()
    private Stage stage

    SpotWizard(String title = Tasks.TITLE) {
        this.title = title
    }

    private buildStage() {
        int count = 1

        accordion.getPanes().setAll(
                new TitledPane("Overview", createOverviewPane()),
                new TitledPane("Step ${count++}: Check image orientation", createCheckOrientationPane()),
                new TitledPane("Step ${count++}: Annotate entire tissue", createAnnotateTissuePane()),
                new TitledPane("Step ${count++}: Annotate specific regions (optional)", createAnnotateRegionsPane()),
                new TitledPane("Step ${count++}: Detect cells (optional)", createCellDetectionPane()),
                new TitledPane("Step ${count++}: Create spots", createSpotsPane()),
                new TitledPane("Step ${count++}: Export spot data", createExportPane())
        )

        def pane = new BorderPane()
        pane.setCenter(accordion)
        accordion.setExpandedPane(accordion.getPanes()[0])
        def scene = new Scene(pane, 500, 600)
        stage = new Stage()
        stage.setScene(scene)
        stage.setTitle(this.title)
        stage.initOwner(getQuPath().getStage())
    }

    Stage getStage() {
        if (stage == null)
            buildStage()
        return stage
    }

    void show() {
        GuiTools.runOnApplicationThread { -> getStage().show()}
    }

//    private void expandNext() {
//        def pane = accordion.getExpandedPane()
//        if (pane == null)
//            return
//        def panes = accordion.getPanes()
//        int ind = panes.indexOf(pane)
//        if (ind >= 0 && ind < panes.size()-1)
//            accordion.setExpandedPane(panes.get(ind+1))
//    }

    /**
     * Create a basic instruction Pane with a standardized layout.
     * @param text instruction text
     * @param bottom optional thing to put at the bottom (usually a pane containing buttons)
     * @param right optional thing to put on the right (usually an icon, or nothing)
     * @return
     */
    private Pane createStandardPane(String text, Node bottom = null, Node right = null) {
        def pane = new BorderPane()
        pane.setCenter(createInstructionTextArea(text))
        if (right != null)
            pane.setRight(right)
        if (bottom != null)
            pane.setBottom(bottom)
        return pane
    }

    /**
     * Wrap buttons in a pane for display, if needed.
     * This can be used to standardize things like layout or padding.
     * @param buttons
     * @return
     */
    private Node createStandardButtons(Button... buttons) {
        for (def button in buttons)
            button.setMaxWidth(Double.MAX_VALUE)
        if (buttons.size() == 1)
            return buttons[0]
        return PaneTools.createColumnGrid(buttons as Node[])
    }

    /**
     * Create a pane giving an overview of the workflow.
     * @return
     */
    private Pane createOverviewPane() {
        def text = "Workflow to associate QuPath cells and annotations with Visium spatial genomics spot data.\n\n" +
                "This makes it possible to identify spot locations within full-resolution whole slide images, " +
                "exporting this data for downstream analysis.\n\n" +
                "To run this, you will need:\n" +
                "* A whole slide image open within a QuPath project\n" +
                "* A .gpr file containing the slide layout information\n" +
                "* A visium-v1_coordinates.txt file containing the barcode whitelist (optional)\n\n" +
                "Note that it it is *highly* recommended to follow the steps below in order!\n" +
                "This is not strictly enforced in case you sometimes really need to return to an earlier step."
        return createStandardPane(text)
    }

    /**
     * Create a pane inviting the user to check the image orientation.
     * @return
     */
    private Pane createCheckOrientationPane() {
        def text = "Check that the image is oriented so that the 'hourglass' shape is at the top left, and 'unfilled circle' at the bottom right.\n\n" +
                "If it isn't, choose one of the options below to rotate the image & reimport it to the project."
        def buttons = createStandardButtons(
                createRotateButton(Rotation.ROTATE_90),
                createRotateButton(Rotation.ROTATE_180),
                createRotateButton(Rotation.ROTATE_270)
        )
        def paneIcons = new FrameIconBuilder().buildCornersIcon()
        createStandardPane(text, buttons, paneIcons)
    }

    /**
     * Create a pane inviting the user to annotate the entire tissue.
     * @return
     */
    private Pane createAnnotateTissuePane() {
        def text = "Create a single annotation surrounding the entire tissue, then click the button below to confirm it.\n\n" +
                "The annotation will then be classified and locked to prevent further editing.\n\n" +
                "Note: If you need to edit the annotation again later, you will have to right-click on it and set it to be unlocked."
        def btn = new Button("Confirm tissue annotation")
        btn.setOnAction { e -> Tasks.confirmTissue(currentImageOrNull()) }
        return createStandardPane(text, createStandardButtons(btn), new VBox(createAnnotationButtons(true)))
    }

    /**
     * Create a pane inviting the user to annotate regions of interest.
     * @return
     */
    private Pane createAnnotateRegionsPane() {
        def text = "Optionally add annotations for specific areas of interest (e.g. necrosis, tumor) " +
                "and manually assign classifications to these (under the 'Annotations' tab).\n\n" +
                "If available, distances between each spot and each annotation class will be calculated " +
                "and export along with all other spot data in the final step.\n\n" +
                "This can be useful to locate spots within or near to particular tissue components during downstream analysis."
        def btn = new Button("Confirm region annotations")
        btn.setOnAction { e -> Tasks.confirmRegions(currentImageOrNull()) }
        return createStandardPane(text, createStandardButtons(btn), new VBox(createAnnotationButtons(true)))
    }

    /**
     * Create a pane inviting the user to detect cells.
     * @return
     */
    private Pane createCellDetectionPane() {
        def text = "Optionally run cell detection. " +
                "This allows cells to be counted within spots later and included in any export.\n\n" +
                "You can run QuPath's cell detection command on the entire tissue annotation, but if you have " +
                "multiple annotations this can become confusing and error-prone (e.g. detecting the same cells twice " +
                "in different annotations).\n\n"
                "To avoid this you can instead apply the following steps:\n" +
                "1 - Create a duplicate image, containing only the entire tissue annotation\n" +
                "2 - Detect & optionally classify cells in the duplicate image\n" +
                "3 - Import the cells from the duplicate image.\n\n" +
                "For cell detection you can use any QuPath commands - see " +
                "https://qupath.readthedocs.io/en/latest/docs/tutorials/cell_detection.html for details"

        def btnDuplicate = new Button("Create duplicate image")
        btnDuplicate.setOnAction {e -> Tasks.addCellDetectionImage(currentProjectOrNull(), currentImageOrNull()) }

        def btnImportCells = new Button("Import cells")
        btnImportCells.setOnAction {e -> Tasks.importCells(currentProjectOrNull(), currentImageOrNull()) }

        return createStandardPane(text, createStandardButtons(btnDuplicate, btnImportCells))
    }

    /**
     * Create a pane inviting the user to import spots.
     * @return
     */
    private Pane createSpotsPane() {
        def text = "Draw ellipse annotations around the 4 corner markers in the image (illustrated in red).\n\n" +
                "Then click 'Create spots' to import the spots and align them according to the corner markers.\n\n" +
                "Reading the spot data requires\n" +
                "* A .gpr file containing the slide layout information\n" +
                "* A visium-v1_coordinates.txt file containing the barcode whitelist (optional)\n\n" +
                "If you copy these files to be within the current QuPath project, QuPath will automatically find them.\n\n" +
                "The coordinates.txt file is needed if you want the barcodes to be associated with each spot, " +
                "because these are normally absent from the .gpr file. " +
                "Alternatively, if a 'barcode' column is available within the .gpr file this will be used instead.\n\n" +
                "Note: You will be prompted by a block ID. You can check if this is correct by looking at the markers in the " +
                "top left of the image; the 'empty' circle to the right of the hourglass appears in a different location for each block.\n\n"
        def btn = new Button("Create spots")
        btn.setOnAction {e -> Tasks.importSpots(currentImageOrNull()) }
        def paneIcons = new FrameIconBuilder().buildCornersIcon(new Color(0.8, 0.2, 0.2))
        def paneDrawing = new BorderPane(createAnnotationButtons(false, PathTools.MOVE, PathTools.ELLIPSE))
        def paneRight = new BorderPane(paneIcons)
        paneRight.setTop(paneDrawing)
        return createStandardPane(text, createStandardButtons(btn), paneRight)
    }

    /**
     * Create a pane inviting the user to export spot data.
     * @return
     */
    private Pane createExportPane() {
        def text = "Click the button below to export the spot data to a text file for downstream analysis.\n\n" +
                "Optionally use 'View -> Show measurement maps' to visualize measurements associated with spots."
        def btnExportData = new Button("Export spot data")
        btnExportData.setOnAction {e -> Tasks.exportSpotData(currentImageOrNull()) }
        return createStandardPane(text, createStandardButtons(btnExportData))
    }

    /**
     * Get the image that is currently open in the QuPath GUI, or null.
     * (Note that QP.getCurrentImageData() cannot be used in GUIs created within a script)
     * @return
     */
    private ImageData<BufferedImage> currentImageOrNull() {
        def imageData = getQuPath().getImageData()
        if (imageData == null) {
            Dialogs.showNoImageError(title)
            return null
        }
        return imageData
    }

    /**
     * Get the project that is currently open in the QuPath GUI, or null.
     * (Note that QP.getProject() cannot be used in GUIs created within a script)
     * @return
     */
    private Project<BufferedImage> currentProjectOrNull() {
        def project = getQuPath().getProject()
        if (project == null) {
            Dialogs.showNoProjectError(title)
            return null
        }
        return project
    }

    /**
     * Create a pane containing the most useful area annotation tools.
     * @param doVertical if true and there are multiple tools, arrange buttons vertically;
     *                   otherwise they will be arranged horizontally
     * @param tools requested tools, or null to use defaults (Move, Polygon, Brush, Wand)
     * @return
     */
    private Node createAnnotationButtons(boolean doVertical, PathTool... tools) {
        if (!tools) {
            def toolsList = [PathTools.MOVE, PathTools.POLYGON, PathTools.BRUSH]
            toolsList.addAll(getQuPath().getAvailableTools().findAll {it.getName().toLowerCase().startsWith("wand") })
            tools = toolsList as PathTool[]
        }
        def buttons = tools.collect {
            return ActionTools.createToggleButton(getQuPath().getToolAction(it), true)
        }
        if (buttons.size() == 1)
            return buttons[0]
        if (doVertical) {
            def pane = PaneTools.createRowGrid(buttons as Node[])
            pane.setVgap(5)
            pane.setPadding(new Insets(5))
            return pane
        } else {
            def pane = PaneTools.createColumnGrid(buttons as Node[])
            pane.setHgap(5)
            pane.setPadding(new Insets(5))
            return pane
        }
    }

    /**
     * Create a standard text area to show instructions.
     * @param text
     * @return
     */
    private TextArea createInstructionTextArea(String text) {
        def textArea = new TextArea(text)
        textArea.setWrapText(true)
        textArea.setEditable(false)
        return textArea
    }

    /**
     * Create a button to rotate the current image by an increment of 90 degrees,
     * adding the new image to the current project.
     * @param rotation
     * @return
     */
    private Button createRotateButton(Rotation rotation) {
        String text
        switch (rotation) {
            case Rotation.ROTATE_90: text = "Rotate 90°"; break
            case Rotation.ROTATE_180: text = "Rotate 180°"; break
            case Rotation.ROTATE_270: text = "Rotate 270°"; break
            default: throw new IllegalArgumentException("Unsupported rotation $rotation}")
        }
        def button = new Button(text)
        button.setTooltip(new Tooltip(text + " clockwise & add to project"))
        button.setOnAction {e -> Tasks.addRotatedImage(currentProjectOrNull(), currentImageOrNull(), rotation)}
        button.setMaxWidth(Double.MAX_VALUE)
        return button
    }


    /**
     * Class to help create a visualization of the frame surrounding the spots.
     * This is useful as an icon to demonstrate the correct orientation.
     */
    class FrameIconBuilder {

        private double radius = 5.0
        private double strokeWidth = 2.0
        private Color defaultColor = new Color(0.5, 0.5, 0.5)
        private double fillOpacity = 0.5
        private double strokeOpacity = 0.8
        private Color  fill = new Color(defaultColor.red, defaultColor.green, defaultColor.blue, fillOpacity)
        private Color  outline = new Color(defaultColor.red, defaultColor.green, defaultColor.blue, strokeOpacity)

        /**
         * Build an icon to depict frame spots at the corners of the image, which each have a characteristic shape.
         * @param cornerColor optionally specify a color to highlight the 4 most distant frame spots.
         * @return a node that may be displayed
         */
        Node buildCornersIcon(Color cornerColor = null) {
            def pane = new AnchorPane()
            def list = pane.getChildren()

            double r = radius
            double space = r * 3.5
            double vSpace = space
            double x, y, xOrigin, yOrigin

            // Top left (hourglass)
            x = xOrigin + r
            y = yOrigin + r
            list << createCircle(x, y, true)
            list << createCircle(x+space, y)
            list << createCircle(x+space*2, y)
            y += vSpace
            x = xOrigin + r + space/2.0
            list << createCircle(x, y)
            list << createCircle(x+space, y)
            y += vSpace
            x = xOrigin + r
            list << createCircle(x, y)
            list << createCircle(x+space, y)
            list << createCircle(x+space*2, y)

            // Top right (filled circle)
            xOrigin = r * 14
            y = yOrigin + r
            x = xOrigin + r + space/2.0
            list << createCircle(x, y)
            list << createCircle(x+space, y, true)
            y += vSpace
            x = xOrigin + r
            list << createCircle(x, y)
            list << createCircle(x+space, y)
            list << createCircle(x+space*2, y)
            y += vSpace
            x = xOrigin + r + space/2.0
            list << createCircle(x, y)
            list << createCircle(x+space, y)

            // Bottom right (open circle)
            xOrigin = r * 14
            yOrigin = r * 14
            y = yOrigin + r
            x = xOrigin + r + space/2.0
            list << createCircle(x, y)
            list << createCircle(x+space, y)
            y += vSpace
            x = xOrigin + r
            list << createCircle(x, y)
            list << createCircle(x+space*2, y)
            y += vSpace
            x = xOrigin + r + space/2.0
            list << createCircle(x, y)
            list << createCircle(x+space, y, true)

            // Bottom left (triangle)
            xOrigin = 0
            yOrigin = r * 14
            y = yOrigin + r
            x = xOrigin + r + space
            list << createCircle(x, y)
            y += vSpace
            x = xOrigin + r + space/2.0
            list << createCircle(x, y)
            list << createCircle(x+space, y)
            y += vSpace
            x = xOrigin + r
            list << createCircle(x, y, true)
            list << createCircle(x+space, y)
            list << createCircle(x+space*2, y)

            if (cornerColor != null && cornerColor != defaultColor) {
                fill = new Color(cornerColor.red, cornerColor.green, cornerColor.blue, fillOpacity)
                outline = new Color(cornerColor.red, cornerColor.green, cornerColor.blue, strokeOpacity)
                def corners = list.findAll {it.getProperties().getOrDefault("corner", Boolean.FALSE)}
                for (c in corners) {
                    ((Circle)c).setFill(fill)
                    ((Circle)c).setStroke(outline)
                }
            }

            pane = new BorderPane(pane)
            pane.setPadding(new Insets(radius*2))

            return pane
        }


        private Circle createCircle(double x = 0, double y = 0, boolean isCorner = false) {
            def circle = new Circle(x, y, radius)
            circle.setFill(fill)
            circle.setStroke(outline)
            circle.setStrokeWidth(strokeWidth)
            if (isCorner)
                circle.getProperties().put("corner", Boolean.TRUE)
            return circle
        }

    }

}

/**
 * Useful tasks performed by the workflow.
 * These have been separated so that they can potentially be called from a batch script.
 */
class Tasks {

    /**
     * Title to use in dialogs.
     */
    static String TITLE = "Spatial transcriptomics workflow"

    /**
     * Export the spot data.
     * We can't use any of QuPath's 'standard' detection or annotation export options because we want something more
     * customized to include only relevant spots and contained objects.
     *
     * @param imageData the image data containing the spots to export
     * @param fileOutput optional output file; if not specified, a file chooser will be shown
     */
    static exportSpotData(ImageData<BufferedImage> imageData, File fileOutput = null) {
        if (imageData == null)
            return
        

        Predicate<PathObject> frameFilter = (PathObject p) -> p.getPathClass()?.getBaseClass() == Classes.FRAME_CLASS
        Predicate<PathObject> spotFilter = (PathObject p) -> p.getPathClass()?.getBaseClass() == Classes.SPOT_CLASS
        Predicate<PathObject> otherDetectionFilter = PathObjectFilter.DETECTIONS_ALL.and(frameFilter.negate().and(spotFilter.negate()))

        def hierarchy = imageData.getHierarchy()
        def spots = hierarchy.getFlattenedObjectList(null).stream().filter(spotFilter).collect(Collectors.toList())
        if (!spots) {
            Dialogs.showErrorMessage(TITLE, "No spots were found in the current image!")
            return
        }
        def project = getProject()
        if (project == null)
            project = getQuPath()?.getProject()
        def entry = project?.getEntry(imageData)
        def defaultName = entry == null ? null : entry.getImageName()
        if (fileOutput == null) {
            fileOutput = Dialogs.promptToSaveFile(TITLE, fileOutput, defaultName, "Tab-delimited file", ".tsv")
            if (fileOutput == null)
                return
        }

        // Check if we have other detections and, if so, what classifications are represented
        def otherDetections = hierarchy.getDetectionObjects().stream()
                .filter(otherDetectionFilter)
                .collect(Collectors.toList())
        Set<PathClass> pathClasses = new TreeSet<>()
        for (d in otherDetections) {
            if (d.getPathClass() != null)
                pathClasses.add(d.getPathClass())
        }

        // Sort for more predictable output
        Collections.sort(spots, DefaultPathObjectComparator.getInstance())

        // Check what measurements we have
        def measurements = new LinkedHashSet<String>()
        for (spot in spots)
            measurements.addAll(spot.getMeasurementList().getMeasurementNames())

        // Get a header line
        def line = ["Name", "Centroid X", "Centroid Y"]
        for (m in measurements)
            line << m
        boolean hasOtherDetections = !otherDetections.isEmpty()
        if (hasOtherDetections)
            line << "Num detections"
        for (pc in pathClasses)
            line << "Num ${pc.toString()}"

        // Loop through the spots and export the data
        def delim = "\t"
        int ndp = 5
        def lines = [String.join(delim, line)]
        for (spot in spots) {
            line.clear()
            line << spot.getName() == null ? "" : spot.getName()
            line << GeneralTools.formatNumber(spot.getROI().getCentroidX(), ndp)
            line << GeneralTools.formatNumber(spot.getROI().getCentroidY(), ndp)
            for (m in measurements) {
                def val = spot.getMeasurementList().getMeasurementValue(m)
                line << GeneralTools.formatNumber(val, ndp)
            }
            def detectionClasses = hierarchy.getObjectsForROI(PathDetectionObject.class, spot.getROI())
                    .stream()
                    .filter(otherDetectionFilter)
                    .map(p -> p.getPathClass() == null ? PathClassFactory.getPathClassUnclassified() : p.getPathClass())
                    .collect(Collectors.toList())
            if (hasOtherDetections)
                line << Long.toString(detectionClasses.size())
            def counts = detectionClasses.countBy {p -> p}
            for (pathClass in pathClasses)
                line << Long.toString(counts.getOrDefault(pathClass, 0))
            lines << String.join(delim, line)
        }

        Files.write(fileOutput.toPath(), lines, StandardCharsets.UTF_8)
    }

    /**
     * Add a rotated image to the specified project.
     * @param project the project to which the image should be added
     * @param imageData the current image
     * @param rotation the rotation to apply
     */
    static addRotatedImage(Project<BufferedImage> project, ImageData<BufferedImage> imageData, Rotation rotation) {
        if (project == null || imageData == null)
            return
        def entry = project.getEntry(imageData)
        if (entry == null) {
            Dialogs.showErrorMessage(TITLE, "No entry found in the specified project for the current image!")
            return
        }
        def server = new TransformedServerBuilder(imageData.getServer())
                .rotate(rotation)
                .build()
        def entryNew = ProjectCommands.addSingleImageToProject(project, server, imageData.getImageType())
        def name = entry.getImageName() + " (rotated)"
        entryNew.setImageName(name)
        getQuPath().refreshProject()
        getQuPath().openImageEntry(entryNew)
    }

    /**
     * Set all existing (area) annotations to represent the tissue.
     * These will be merged if necessary.
     * @param imageData
     */
    static confirmTissue(ImageData<BufferedImage> imageData) {
        if (imageData == null)
            return
        def hierarchy = imageData.getHierarchy()
        def tissueFilter = {PathObject p -> p.getROI()?.isArea() && !(p.getROI() instanceof EllipseROI)
                && (p.getPathClass() == null || p.getPathClass() == Classes.TISSUE_CLASS) }
        def annotations = hierarchy.getAnnotationObjects().findAll(tissueFilter)
        if (annotations.isEmpty()) {
            Dialogs.showErrorMessage(TITLE, "Please annotate an area of tissue!\n\n" +
                    "This should be a polygonal annotation (not a line or ellipse), without any classification set.")
            return
        }
        if (annotations.size() > 1) {
            if (!Dialogs.showConfirmDialog(TITLE, "Only one tissue annotation is permitted - can I merge the ${annotations.size()} existing unclassified/tissue annotations?"))
                return
            mergeAnnotations(hierarchy, annotations)
            annotations = hierarchy.getAnnotationObjects().findAll(tissueFilter)
        }
        def annotation = annotations[0]
        annotation.setPathClass(Classes.TISSUE_CLASS)
        annotation.setLocked(true)
        hierarchy.fireHierarchyChangedEvent(this)
        Dialogs.showInfoNotification(TITLE, "Tissue annotation set!")
    }

    /**
     * Lock all existing classified area annotations.
     * @param imageData
     */
    static confirmRegions(ImageData<BufferedImage> imageData) {
        if (imageData == null)
            return
        def hierarchy = imageData.getHierarchy()
        def annotations = hierarchy.getAnnotationObjects().findAll {it.getROI()?.isArea() && it.getPathClass() != Classes.TISSUE_CLASS}
        if (annotations.isEmpty()) {
            Dialogs.showErrorMessage(TITLE, "No non-tissue area annotations found!\n" +
                    "No changes will be made.")
            return
        }
        def classifiedAnnotations = annotations.findAll {it.getPathClass() != null}
        if (classifiedAnnotations.isEmpty()) {
            Dialogs.showErrorMessage(TITLE, "Your annotations can only be used for distance measurements if they have been classified!\n" +
                    "No changes will be made.")
            return
        }
        classifiedAnnotations.forEach { it.setLocked(true) }
        if (classifiedAnnotations.size() == 1)
            Dialogs.showInfoNotification(TITLE, "Locked one classified annotation")
        else
            Dialogs.showInfoNotification(TITLE, "Locked ${classifiedAnnotations.size()} classified annotations")
    }


    /**
     * Add an image to the project for cell detection.
     * @param imageData
     */
    static addCellDetectionImage(Project<BufferedImage> project, ImageData<BufferedImage> imageData) {
        if (project == null || imageData == null)
            return
        def entry = project.getEntry(imageData)
        if (entry == null) {
            Dialogs.showErrorMessage(TITLE, "No entry found in the specified project for the current image!")
            return
        }
        // Request & duplicate the tissue annotation
        def tissueAnnotations = imageData.getHierarchy().getAnnotationObjects().stream()
                .filter(p -> p.getROI().isArea() && p.getPathClass() == Classes.TISSUE_CLASS)
                .map(p -> PathObjectTools.transformObject(p, null, true))
                .collect(Collectors.toList())
        String nameNew = Dialogs.showInputDialog(TITLE, "Cell detection image name", "Cells-" + entry.getImageName())
        if (nameNew == null)
            return
        def entryNew = project.addDuplicate(entry, true)
        def imageDataNew = entryNew.readImageData()
        imageDataNew.getHierarchy().clearAll()
        if (tissueAnnotations)
            imageDataNew.getHierarchy().addPathObjects(tissueAnnotations)
        entryNew.setImageName(nameNew)
        entryNew.saveImageData(imageDataNew)
        getQuPath()?.refreshProject()
    }

    /**
     * Import cells from another image.
     * @param project
     * @param imageData
     * @param otherHierarchy the object hierarchy containing the cells to import; if not provided, the user will be prompted to select a compatible image from the current project
     * @return
     */
    static importCells(Project<BufferedImage> project, ImageData<BufferedImage> imageData, PathObjectHierarchy otherHierarchy = null) {
        if (imageData == null)
            return
        if (otherHierarchy == null) {
            if (project == null)
                return
            def entry = project.getEntry(imageData)
            if (entry == null) {
                Dialogs.showErrorMessage(TITLE, "No entry found in the specified project for the current image!")
                return
            }
            // Get all the entries that aren't identical to this image but share the same server
            def server = imageData.getServer()
            def possibleEntries = project.getImageList().findAll {
                if (it == entry)
                    return false
                def builder = it.getServerBuilder()
                if (!Objects.equals(server.getURIs(), builder.getURIs()))
                    return false
                try (def serverTemp = builder.build()) {
                    return serverTemp.getPath().equals(server.getPath())
                }
            }
            if (possibleEntries.isEmpty()) {
                Dialogs.showErrorMessage(TITLE, "I could not find any matching images that might contain cells!")
                return
            }
            def choice = Dialogs.showChoiceDialog(TITLE, "Choose image containing cells", possibleEntries, possibleEntries[0])
            if (choice == null)
                return
            otherHierarchy = choice.readHierarchy()
        }
        def cells = otherHierarchy.getCellObjects()
        if (cells.isEmpty()) {
            cells = otherHierarchy.getDetectionObjects()
        }
        if (cells.isEmpty()) {
            Dialogs.showErrorMessage(TITLE, "Unable to find any cells or detections in the specified image!")
            return
        }
        // Consider inserting within the tissue annotation only
        imageData.getHierarchy().insertPathObjects(cells)
        if (cells.size() == 1)
            Dialogs.showInfoNotification(TITLE, "One cell inserted into the hierarchy")
        else
            Dialogs.showInfoNotification(TITLE, "${cells.size()} cells inserted into the hierarchy")
    }

    /**
     * Find files (recursively) within the current project that match a specified filter.
     * @param filter
     * @return
     */
    private static List<File> filesWithinProject(Predicate<Path> filter) {
        def project = getProject()
        if (project == null)
            project = getQuPath()?.getProject()
        if (project == null)
            return Collections.emptyList()
        def dirBase = project == null ? null : Projects.getBaseDirectory(project)
       if (dirBase != null) {
            return Files.walk(dirBase.toPath()).filter(filter).map(p -> p.toFile()).collect(Collectors.toList())
        }
        return Collections.emptyList()
    }

    /**
     * Import spots and add them to an image.
     *
     * @param imageData the current image; fiducial markers as the 4 corners should be indicated with ellipse annotations
     * @param fileGPR the .gpr file containing spot locations; if missing, a file chooser will be shown
     * @param block the block, if known; if missing, the user will be asked to select the block
     * @param fileBarcodes a 'visium-v1_coordinates.txt' file, if available
     */
    static importSpots(ImageData<BufferedImage> imageData, File fileGPR = null, String block = null, File fileBarcodes = null) {
        if (imageData == null)
            return

        // Check we have the fiducial markers that we need
        def rois = imageData.getHierarchy().getAnnotationObjects().findAll({it.getROI() instanceof EllipseROI && it.getPathClass() == null}).collect {it.getROI()}
        print imageData.getHierarchy().getAnnotationObjects()
        print 'ROIS: ' + rois
        if (rois.size() <= 1 || rois.size() > 4) {
            Dialogs.showErrorMessage(TITLE, "Between 2 and 4 anchor points must be marked by ellipse ROIs!" )
            return
        }

        // Check for files & prompt if required
        if (fileGPR == null) {
            def gprFiles = filesWithinProject({ p -> p.toString().toLowerCase().endsWith('.gpr')})
            if (gprFiles) {
                fileGPR = gprFiles[0]
                getQuPath().logger.info("Using GPR file {}", fileGPR.getAbsolutePath())
            } else {
                fileGPR = Dialogs.promptForFile(TITLE, null, "GPR file", ".gpr")
            }
        }
        if (fileBarcodes == null) {
            def barcodeFiles = filesWithinProject({ p -> p.toString().toLowerCase().endsWith('visium-v1_coordinates.txt')})
            if (barcodeFiles) {
                fileBarcodes = barcodeFiles[0]
                getQuPath().logger.info("Using barcode file {}", fileBarcodes.getAbsolutePath())
            }
        }
        if (fileGPR == null) {
            return
        }
        def lines = fileGPR.readLines()
        int i = 0
        def finder = new SpotFinder()
        def mapFiducials = finder.parseBlockMap(lines.find {it.contains('BlockMapFiducials=')})
        def mapOligos = finder.parseBlockMap(lines.find {it.contains('BlockMapOligos=')})
        while (!lines[i].startsWith("Block"))
            i++
        def header = lines[i]
        List<SpotFinder.Spot> spots = []
        for (i = i+1; i < lines.size(); i++) {
            if (lines[i])
                spots << finder.parseSpot(lines[i])
        }

        // Prompt for the block, if needed
        if (block == null) {
            def allBlocks = mapFiducials.keySet() as List
            allBlocks = allBlocks.sort()
            block = Dialogs.showChoiceDialog(TITLE, "Choose block (required to identify the correct grid)", allBlocks, allBlocks[0])
            if (block == null)
                return
        }

        // Extract the spots
        def frameSpots = spots.findAll({it.block == mapFiducials[block]})
        def mainSpots = spots.findAll({it.block == mapOligos[block]})

        // If we have a barcode file, use it
        if (fileBarcodes)
            matchBarcodesToSpots(mainSpots, fileBarcodes)

        // Check for unclassified ellipse rois we can use for alignment
        def region = rois.size() == 2 ? RegionRequest.createInstance(imageData.getServer()) : null
        AffineTransform transform = finder.centroidsToTransform(rois, frameSpots, region)

        def cal = imageData.getServer().getPixelCalibration()
        Function<ROI, PathObject> creator = r -> PathObjects.createDetectionObject(r)
        def frameObjects = frameSpots.collect {it.createObject(transform, cal, creator)}

        def hierarchy = imageData.getHierarchy()
        def existingSpots = hierarchy.getFlattenedObjectList(null)
                .findAll { it.getPathClass()?.getBaseClass() == getPathClass('Spot') ||
                        it.getPathClass() == getPathClass('Frame')}

        hierarchy.removeObjects(existingSpots, true)
        hierarchy.addPathObjects(frameObjects)

        def spotObjects = mainSpots.collect {it.createObject(transform, cal, creator)}

        def annotatedRegions = hierarchy.getAnnotationObjects().findAll {it.getPathClass() != null}
        def pathClasses = annotatedRegions.collect {it.getPathClass()} as Set
        for (pathClass in pathClasses) {
            def tempAnnotations = annotatedRegions.findAll {it.getPathClass() == pathClass}
            DistanceTools.centroidToBoundsDistance2D(
                    spotObjects,
                    tempAnnotations,
                    cal.getPixelWidth(), cal.getPixelHeight(),
                    "Distance centroid to " + pathClass.toString() + " " + cal.pixelWidthUnit)
        }
        hierarchy.insertPathObjects(spotObjects)
    }


    private static matchBarcodesToSpots(List<SpotFinder.Spot> spots, File fileBarcodes) {
        def barcodes = fileBarcodes.readLines().collect {line ->
            def parts = line.split("\t")
            int x = parts[1] as int
            int y = parts[2] as int
            return new Barcode(barcode: parts[0], row: Math.floor((y-1)/2) + 1, column: x)
        }
        def map = barcodes.stream().collect(Collectors.toMap(b -> b.getColumn() + "-" + b.getRow(), b -> b))
        for (spot in spots) {
            String key = spot.column + "-" + spot.row
            def barcode = map.get(key)
            spot.barCode = barcode.barcode
        }
    }

    static class Barcode {
        String barcode
        int row, column
    }

}


/**
 * Some useful PathClasses
 */
class Classes {
    public final static TISSUE_CLASS = getPathClass("Tissue", getColorRGB(20, 20, 200))
    public final static SPOT_CLASS = getPathClass("Spot", getColorRGB(255, 80, 120))
    public final static FRAME_CLASS = getPathClass("Frame", getColorRGB(180, 180, 180))
}

/**
 * Helper methods for aligning spots from a .gpr file within an image.
 */
class SpotFinder {

    AffineTransform centroidsToTransform(List<ROI> rois, List<Spot> frameSpots, ImageRegion region = null) {
        if (rois.size() < 2 || rois.size() > 4) {
            throw new IllegalArgumentException("Between 2 and 4 ROIs should be drawn (at the frame corners)!")
        }

        // Arrange points clockwise about the centroid
        def coords = rois.collect {new Coordinate(it.getCentroidX(), it.getCentroidY())}
        double cx, cy
        if (coords.size() == 2 && region != null) {
            cx = region.getX() + region.getWidth()/2.0
            cy = region.getY() + region.getHeight()/2.0
        } else {
            cx = coords.stream().mapToDouble(c -> c.x).average().getAsDouble()
            cy = coords.stream().mapToDouble(c -> c.y).average().getAsDouble()
        }
        def topLeft = coords.find {it.x < cx && it.y < cy}
        def topRight = coords.find {it.x > cx && it.y < cy}
        def bottomLeft = coords.find {it.x < cx && it.y > cy}
        def bottomRight = coords.find {it.x > cx && it.y > cy}
        def frameTopRow = frameSpots.findAll {it.y == frameSpots[0].y}
        def frameBottomRow = frameSpots.findAll {it.y == frameSpots[-1].y}
        List<Double> sourcePoints = []
        List<Double> targetPoints = []

        if (topLeft != null) {
            sourcePoints.addAll([topLeft.x, topLeft.y])
            targetPoints.addAll([frameTopRow[0].x, frameTopRow[0].y])
        }
        if (topRight != null) {
            sourcePoints.addAll([topRight.x, topRight.y])
            targetPoints.addAll([frameTopRow[-1].x, frameTopRow[-1].y])
        }
        if (bottomLeft != null) {
            sourcePoints.addAll([bottomLeft.x, bottomLeft.y])
            targetPoints.addAll([frameBottomRow[0].x, frameBottomRow[0].y])
        }
        if (bottomRight != null) {
            sourcePoints.addAll([bottomRight.x, bottomRight.y])
            targetPoints.addAll([frameBottomRow[-1].x, frameBottomRow[-1].y])
        }
        try (def scope = new PointerScope()) {
            def matSource = new Mat(sourcePoints as double[])
            matSource = matSource.reshape(1, sourcePoints.size()/2 as int)
            def matTarget = new Mat(targetPoints as double[])
            matTarget = matTarget.reshape(1, targetPoints.size()/2 as int)
            Mat matTransform
            if (sourcePoints.size() == 4)
                matTransform = opencv_calib3d.estimateAffinePartial2D(matSource, matTarget, null,
                        opencv_calib3d.LMEDS, 3, 2000, 0.99, 10)
            else
                matTransform = opencv_calib3d.estimateAffine2D(matSource, matTarget, null,
                    opencv_calib3d.LMEDS, 3, 2000, 0.99, 10)

            def idx = matTransform.createIndexer()
            def transform = new AffineTransform([
                    idx.getDouble(0, 0),
                    idx.getDouble(1, 0),
                    idx.getDouble(0, 1),
                    idx.getDouble(1, 1),
                    idx.getDouble(0, 2),
                    idx.getDouble(1, 2)
            ] as double[])
            transform.invert()
            return transform
        }
    }


    Spot parseSpot(String line) {
        def parts = line.split("\t")
        String barcode = parts.size() > 9 ? parts[9] : null
        return new Spot(
                block: parts[0] as int,
                column: parts[1] as int,
                row: parts[2] as int,
                id: parts[3] as String,
                name: parts[4] as String,
                x: parts[5] as int,
                y: parts[6] as int,
                diameter: parts[7] as int,
                flags: parts[8] as int,
                barCode: barcode
        )
    }


    Map<String, Integer> parseBlockMap(String line) {
        if (line.contains('='))
            line = line.substring(line.lastIndexOf('=')+1)
        line = line.replaceAll('"', '')
        def map = [:]
        for (block in line.split(',')) {
            def s = block.split(':')
            map.putAt(s[0].trim(), s[1].trim() as int)
        }
        return map
    }



    class Spot {
        int block
        int column
        int row
        String id
        String name
        int x
        int y
        int diameter
        int flags
        String barCode

        ROI createROI(AffineTransform transform, PixelCalibration cal) {
            double scaleFactor = 1.25 // Scale factor to correct the spot size
            double radiusH = (diameter * scaleFactor) / cal.getPixelWidth().doubleValue() / 2.0
            double radiusV = (diameter * scaleFactor) / cal.getPixelHeight().doubleValue() / 2.0
            def pt = new Point2D.Double(x, y)
            transform.transform(pt, pt)
            return ROIs.createEllipseROI(pt.getX()-radiusH, pt.getY()-radiusV,
                    radiusH*2, radiusV*2, ImagePlane.getDefaultPlane())
        }



        PathObject createObject(AffineTransform transform, PixelCalibration cal,
                                Function<ROI, PathObject> creator,
                                boolean addMeasurements = true,
                                Random rand = null) {
//            def pathObject = PathObjects.createDetectionObject(createROI(transform, cal))
            def pathObject = creator.apply(createROI(transform, cal))
            if (barCode)
                pathObject.setName(barCode)
            else
                pathObject.setName(name)
            if (name.toLowerCase().trim() == 'frame')
                pathObject.setPathClass(Classes.FRAME_CLASS)
            else {
                pathObject.setPathClass(Classes.SPOT_CLASS)
//                pathObject.setPathClass(getDerivedPathClass(Classes.SPOT_CLASS, name))
                if (rand != null)
                    pathObject.setColorRGB(getColorRGB(rand.nextInt(255), rand.nextInt(255), rand.nextInt(255)))
            }
            if (addMeasurements) {
                try (def ml = pathObject.getMeasurementList()) {
                    if (id != "F") {
                        try {
                            ml.putMeasurement("ID", Integer.parseInt(id))
                        } catch (Exception e) {}
                    }
                    ml.putMeasurement("Block", block)
                    ml.putMeasurement("Column", column)
                    ml.putMeasurement("Row", row)
                    ml.putMeasurement("x", x)
                    ml.putMeasurement("y", y)
                    ml.putMeasurement("Diameter", diameter)
                    ml.putMeasurement("Flags", flags)
                }
            }
            pathObject.setLocked(true)
            return pathObject
        }

        String toString() {
            return String.format('Spot: %d, %d, %s', x, y, id)
        }

    }
}