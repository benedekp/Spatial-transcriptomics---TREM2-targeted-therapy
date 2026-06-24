import org.locationtech.jts.geom.Geometry
import qupath.lib.common.GeneralTools
import qupath.lib.objects.PathObject
import qupath.lib.objects.PathObjects
import qupath.lib.roi.GeometryTools
import qupath.lib.roi.ROIs

import static qupath.lib.gui.scripting.QPEx.*

// Some things you might want to change
double expandMarginMicrons = 10.0
def colorOuterMargin = getColorRGB(0, 200, 0)
def lockAnnotations = true

// Extract the main info we need
def imageData = getCurrentImageData()
def hierarchy = imageData.getHierarchy()
def server = imageData.getServer()

// We need the pixel size
def cal = server.getPixelCalibration()
if (!cal.hasPixelSizeMicrons()) {
  print 'We need the pixel size information here!'
  return
}
if (!GeneralTools.almostTheSame(cal.getPixelWidthMicrons(), cal.getPixelHeightMicrons(), 0.0001)) {
  print 'Warning! The pixel width & height are different; the average of both will be used'
}

// Create an empty list for annotations
listOfAnn = []

// Change 1: Iterate through detections instead of annotations
getDetectionObjects().each { detection ->

    // Change 2: Filter detections by name
    def name = detection.getPathClass().getName()
    if (name == "Plaque" || name == "TREM2+Plaque") {

        // Extract the ROI & plane
        def roiOriginal = detection.getROI()
        def plane = roiOriginal.getImagePlane()

        // Calculate how much to expand
        double expandPixels = expandMarginMicrons / cal.getAveragedPixelSizeMicrons()
        def areaDetection = roiOriginal.getGeometry()

        // Get the outer margin area
        def geomOuter = areaDetection.buffer(expandPixels)
        geomOuter = geomOuter.difference(areaDetection)
        def roiOuter = GeometryTools.geometryToROI(geomOuter, plane)

        // Change 3: Create new annotations with the modified name
        def annotationOuter = PathObjects.createAnnotationObject(roiOuter)
        annotationOuter.setName(name + "_10um")
        annotationOuter.setColorRGB(colorOuterMargin)
        annotationOuter.setPathClass(detection.getPathClass()) // Keep the same classification

        listOfAnn << annotationOuter
    }
}

// Add the annotations
hierarchy.getSelectionModel().clearSelection()
listOfAnn.each { it.setLocked(lockAnnotations) }
hierarchy.addPathObjects(listOfAnn)
