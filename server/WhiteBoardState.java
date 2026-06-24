
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * @author Karthik Kannan (1739619)
 */
public class WhiteBoardState {

    private final List<JSONObject> drawActions = new ArrayList<>();

    public synchronized void addAction(JSONObject action) {
        drawActions.add(action);
    }

    public synchronized List<JSONObject> getActions() {
        return new ArrayList<>(drawActions);
    }

    public synchronized void clear() {
        drawActions.clear();
    }

    public synchronized String serialize() {
        JSONArray array = new JSONArray();
        for (JSONObject action : drawActions) {
            JSONObject clean = new JSONObject(action.toString());
            clean.remove("isSync");
            array.put(clean);
        }
        return array.toString();
    }

    public synchronized void deserialize(String json) {
        drawActions.clear();
        JSONArray array = new JSONArray(json);
        for (int i = 0; i < array.length(); i++) {
            JSONObject action = array.getJSONObject(i);
            action.remove("isSync");
            drawActions.add(action);
        }
    }
}
