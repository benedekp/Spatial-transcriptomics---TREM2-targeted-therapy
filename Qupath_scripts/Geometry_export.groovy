import java.util.stream.Collectors
import org.apache.commons.io.FilenameUtils;

// Get the wsi name without the type extension
def imageData = getCurrentImageData()
def server = imageData.getServer()
String wsi_path = server.getPath()
String wsi_name = FilenameUtils.getBaseName(new File(wsi_path).getName());

// Get the user's Downloads directory
def downloadsDir = System.getProperty("user.home") + File.separator + "Downloads"

// Define the output path in the Downloads directory
def output_path = downloadsDir + File.separator + wsi_name + ".tsv"
def header = "Plaque ID\tnPoints\tShapes"

def listOfPoints = getAnnotationObjects().findAll {it.getName() == null || !it.getName().startsWith("Tile ")}.stream().map(e -> e.getROI().getAllPoints()).collect(Collectors.toList())
int index = 0
new File(output_path).withWriter { fw ->
    fw.writeLine(header)
    listOfPoints.forEach { points ->
        fw.write(index++ + "\t" + points.size() + "\t")
        String line = points.stream().map(e -> String.format("(%f,%f)", e.getX(), e.getY())).collect( Collectors.joining(",") )
        fw.writeLine(line)
    }
}

print "Done!"