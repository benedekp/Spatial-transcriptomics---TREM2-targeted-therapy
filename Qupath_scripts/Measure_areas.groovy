import qupath.lib.objects.*
import qupath.lib.roi.interfaces.ROI
import qupath.lib.images.servers.PixelCalibration
import org.locationtech.jts.geom.Geometry

// Get the current image data and hierarchy
def imageData = getCurrentImageData()
def hierarchy = imageData.getHierarchy()
def server = imageData.getServer()
PixelCalibration cal = server.getPixelCalibration()

// Get all objects, including annotations, cells, and others
def allObjects = hierarchy.getObjects(null, null)

// Filter objects to include only those with a classification and an ROI
def classifiedObjectsWithROI = allObjects.findAll { it.getPathClass() != null && it.getROI() != null }

// Get all the detections with class "Spot"
def detections = hierarchy.getDetectionObjects().findAll { it.getPathClass() != null && it.getPathClass().getName() == 'Spot' }

// Define the size of the sublists to work with
int subListLength = 128

// Split into smaller lists
def littleLists = detections.collate(subListLength)

// Process the little lists in parallel
littleLists.parallelStream().forEach { list ->
    list.each { detection ->
        ROI detectionROI = detection.getROI()
        Geometry detectionGeometry = detectionROI?.getGeometry()
        Geometry nonPlaqueGeometry = detectionGeometry.clone() as Geometry

        // First pass: iterate through objects with class 'Plaque' and update nonPlaqueGeometry
        classifiedObjectsWithROI.findAll { it.getPathClass().getName() == 'Plaque' && it.getName() == null }.each { plaqueObj ->
            Geometry plaqueGeometry = plaqueObj.getROI()?.getGeometry()
            if (plaqueGeometry) {
                nonPlaqueGeometry = nonPlaqueGeometry.difference(plaqueGeometry)
            }
        }

        // Calculate the plaque area
        double plaqueArea = detectionGeometry.getArea() - nonPlaqueGeometry.getArea()

        // Second pass: iterate through objects with class 'TREM2+Plaque' and update nonPlaqueGeometry
        classifiedObjectsWithROI.findAll { it.getPathClass().getName() == 'TREM2+Plaque' && it.getName() == null }.each { TREM2plaqueObj ->
            Geometry TREM2plaqueGeometry = TREM2plaqueObj.getROI()?.getGeometry()
            if (TREM2plaqueGeometry) {
                nonPlaqueGeometry = nonPlaqueGeometry.difference(TREM2plaqueGeometry)
            }
        }

        // Calculate the TREM2+Plaque area
        double TREM2plaqueArea = detectionGeometry.getArea() - nonPlaqueGeometry.getArea() - plaqueArea

        // Third pass: iterate through objects with class 'Plaque_10um' and calculate intersection with nonPlaqueGeometry
        double plaque10umArea = 0.0
        classifiedObjectsWithROI.findAll { it.getPathClass().getName() == 'Plaque' }.each { plaque10umObj ->
            Geometry plaque10umGeometry = plaque10umObj.getROI()?.getGeometry()
            if (plaque10umGeometry) {
                Geometry intersectionGeometry = nonPlaqueGeometry.intersection(plaque10umGeometry)
                if (intersectionGeometry && !intersectionGeometry.isEmpty()) {
                    plaque10umArea += intersectionGeometry.getArea()
                }
            }
        }

        // Fourth pass: iterate through objects with class 'TREM2+Plaque_10um' and calculate intersection with nonPlaqueGeometry
        double TREM2plaque10umArea = 0.0
        classifiedObjectsWithROI.findAll { it.getPathClass().getName() == 'TREM2+Plaque' }.each { TREM2plaque10umObj ->
            Geometry TREM2plaque10umGeometry = TREM2plaque10umObj.getROI()?.getGeometry()
            if (TREM2plaque10umGeometry) {
                Geometry intersectionGeometry = nonPlaqueGeometry.intersection(TREM2plaque10umGeometry)
                if (intersectionGeometry && !intersectionGeometry.isEmpty()) {
                    TREM2plaque10umArea += intersectionGeometry.getArea()
                }
            }
        }

        // Convert areas to microns squared
        plaqueArea *= (cal.getPixelWidthMicrons() * cal.getPixelHeightMicrons())
        TREM2plaqueArea *= (cal.getPixelWidthMicrons() * cal.getPixelHeightMicrons())
        plaque10umArea *= (cal.getPixelWidthMicrons() * cal.getPixelHeightMicrons())
        TREM2plaque10umArea *= (cal.getPixelWidthMicrons() * cal.getPixelHeightMicrons())

        // Add the measurements to the detection
        def measurementList = detection.getMeasurementList()
        measurementList.putMeasurement('Plaque Area', plaqueArea)
        measurementList.putMeasurement('AB+Plaque Area', TREM2plaqueArea)
        measurementList.putMeasurement('Plaque_10um Area_n', plaque10umArea)
        measurementList.putMeasurement('AB+Plaque_10um Area', TREM2plaque10umArea)
    }
}

// Fire objects changed event to notify the GUI to update (if open)
fireHierarchyUpdate()