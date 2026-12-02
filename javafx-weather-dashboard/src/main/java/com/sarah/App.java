package com.sarah;

import java.time.DateTimeException;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.PauseTransition;
import javafx.animation.Timeline;
import javafx.application.Application;
import javafx.concurrent.Task;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.chart.LineChart;
import javafx.scene.chart.NumberAxis;
import javafx.scene.chart.XYChart;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.stage.Stage;
import javafx.util.Duration;
import javafx.util.StringConverter;

/**
 * JavaFX entry point and location-search scene for the weather application.
 */
public class App extends Application {
    private static final DateTimeFormatter LOCATION_TIME_FORMAT = DateTimeFormatter.ofPattern("h:mm a z");
    private static final DateTimeFormatter FORECAST_DATE_FORMAT = DateTimeFormatter.ofPattern("MM/dd");

    private final GeocodingService geocodingService = new GeocodingService();
    private final WeatherService weatherService = new WeatherService();
    private final TimeBasedGreeting timeBasedGreeting = new TimeBasedGreeting();
    private final TemperatureConverter temperatureConverter = new TemperatureConverter();
    private final WeatherDescriptionMapper weatherDescriptionMapper = new WeatherDescriptionMapper();
    private final ExecutorService searchExecutor = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "location-search");
        thread.setDaemon(true);
        return thread;
    });

    private Location selectedLocation;
    private Label greetingLabel;
    private Label statusLabel;
    private VBox resultsBox;
    private VBox locationSearchContent;
    private BorderPane root;
    private Task<List<Location>> activeSearch;
    private Task<WeatherForecast> activeForecastTask;
    private Timeline locationClockTimeline;
    private Label dashboardStatusLabel;
    private Label currentTimeLabel;
    private Label currentTemperatureLabel;
    private Label currentWeatherDescriptionLabel;
    private ImageView currentWeatherIconView;
    private ImageView dogImageView;
    private HBox dailyForecastCards;
    private Label dailyForecastTitle;
    private ScrollPane dailyForecastScrollPane;
    private VBox dailyForecastPanel;
    private TemperatureUnit selectedTemperatureUnit = TemperatureUnit.CELSIUS;
    private ZoneId selectedLocationZone = ZoneId.systemDefault();
    private WeatherForecast currentForecast;
    private DailyForecast selectedDailyForecast;
    private boolean dashboardVisible;
    private int searchGeneration;
    private int forecastRequestGeneration;

    @Override
    public void start(Stage stage) {
        ZonedDateTime localTime = ZonedDateTime.now();
        greetingLabel = new Label(timeBasedGreeting.getGreeting(localTime));
        greetingLabel.setStyle("-fx-font-size: 32px; -fx-font-weight: bold; -fx-text-fill: white;");
        greetingLabel.setWrapText(true);
        greetingLabel.setAlignment(Pos.CENTER);

        TextField searchField = new TextField();
        searchField.setPromptText("Search for a city or location");
        searchField.setMaxWidth(480);
        searchField.setStyle("-fx-font-size: 16px; -fx-padding: 14px 18px; -fx-background-radius: 12px;");

        statusLabel = new Label("Start typing to find a location.");
        statusLabel.setStyle("-fx-font-size: 13px; -fx-text-fill: white;");
        resultsBox = new VBox(8);
        resultsBox.setMaxWidth(480);
        ScrollPane resultsScrollPane = new ScrollPane(resultsBox);
        resultsScrollPane.setFitToWidth(true);
        resultsScrollPane.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        resultsScrollPane.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        resultsScrollPane.setPrefViewportHeight(220);
        resultsScrollPane.setMinViewportHeight(0);
        resultsScrollPane.setMaxHeight(220);
        resultsScrollPane.setMaxWidth(480);
        resultsScrollPane.setStyle("-fx-background-color: transparent; -fx-background: transparent;");

        PauseTransition searchDelay = new PauseTransition(Duration.millis(350));
        searchDelay.setOnFinished(event -> searchLocations(searchField.getText()));
        searchField.textProperty().addListener((observable, oldValue, newValue) -> {
            searchDelay.stop();
            searchGeneration++;
            if (activeSearch != null) {
                activeSearch.cancel();
            }
            resultsBox.getChildren().clear();
            if (newValue == null || newValue.trim().isEmpty()) {
                statusLabel.setText("Start typing to find a location.");
            } else {
                statusLabel.setText("Searching...");
                searchDelay.playFromStart();
            }
        });
        searchField.setOnAction(event -> {
            searchDelay.stop();
            searchLocations(searchField.getText());
        });

        locationSearchContent = new VBox(18, greetingLabel, searchField, statusLabel, resultsScrollPane);
        locationSearchContent.setAlignment(Pos.CENTER);
        locationSearchContent.setPadding(new Insets(36));
        locationSearchContent.setMaxWidth(560);

        root = new BorderPane(locationSearchContent);
        updateBackground(localTime);
        Scene scene = new Scene(root, 900, 650);
        var chartStylesheet = App.class.getResource("/com/sarah/hourly-forecast.css");
        if (chartStylesheet == null) {
            throw new IllegalStateException("Could not load hourly forecast chart stylesheet.");
        }
        scene.getStylesheets().add(chartStylesheet.toExternalForm());
        stage.setTitle("Weather Dashboard");
        stage.setMinWidth(520);
        stage.setMinHeight(420);
        stage.setScene(scene);
        stage.show();
        searchField.requestFocus();
    }

    /**
     * Returns the location selected from the search results, if one has been chosen.
     *
     * @return the selected location, or {@code null} before a selection
     */
    public Location getSelectedLocation() {
        return selectedLocation;
    }

    @Override
    public void stop() {
        stopLocationClock();
        if (activeSearch != null) {
            activeSearch.cancel();
        }
        cancelForecastRequest();
        searchExecutor.shutdownNow();
    }

    private void searchLocations(String query) {
        if (query == null || query.trim().isEmpty()) {
            return;
        }

        int generation = ++searchGeneration;
        if (activeSearch != null) {
            activeSearch.cancel();
        }
        statusLabel.setText("Searching...");
        resultsBox.getChildren().clear();

        Task<List<Location>> searchTask = new Task<List<Location>>() {
            @Override
            protected List<Location> call() throws Exception {
                return geocodingService.searchLocations(query);
            }
        };
        activeSearch = searchTask;
        searchTask.setOnSucceeded(event -> {
            if (generation == searchGeneration) {
                showLocations(searchTask.getValue());
            }
        });
        searchTask.setOnFailed(event -> {
            if (generation == searchGeneration) {
                statusLabel.setText("Could not search locations: " + searchTask.getException().getMessage());
            }
        });
        searchExecutor.execute(searchTask);
    }

    private void showLocations(List<Location> locations) {
        resultsBox.getChildren().clear();
        if (locations.isEmpty()) {
            statusLabel.setText("No matching locations were found. Try another search.");
            return;
        }

        statusLabel.setText("Select a location:");
        for (Location location : locations) {
            Button resultButton = new Button(location.toString());
            resultButton.setAlignment(Pos.CENTER_LEFT);
            resultButton.setMaxWidth(Double.MAX_VALUE);
            resultButton.setStyle("-fx-font-size: 14px; -fx-padding: 12px 16px; "
                    + "-fx-background-color: white; -fx-background-radius: 8px; "
                    + "-fx-text-fill: #17324d;");
            resultButton.setOnAction(event -> selectLocation(location));
            resultsBox.getChildren().add(resultButton);
        }
    }

    private void selectLocation(Location location) {
        ZoneId locationZone = ZoneId.systemDefault();
        if (location.getTimezone() != null && !location.getTimezone().trim().isEmpty()) {
            try {
                locationZone = ZoneId.of(location.getTimezone());
            } catch (DateTimeException exception) {
                statusLabel.setText("Could not select " + location + ": its timezone is invalid.");
                return;
            }
        }
        selectedLocation = location;
        selectedLocationZone = locationZone;
        ZonedDateTime localTime = ZonedDateTime.now();
        greetingLabel.setText(timeBasedGreeting.getGreeting(localTime));
        statusLabel.setText("Selected: " + location);
        showWeatherDashboard(location);
    }

    private void updateBackground(ZonedDateTime localTime) {
        String gradient = timeBasedGreeting.isEvening(localTime)
                ? "linear-gradient(to bottom right, #172b59, #687db2)"
                : "linear-gradient(to bottom right, #5372bb, #bed1ff)";
        root.setStyle("-fx-background-color: " + gradient + ";");
    }

    private void showWeatherDashboard(Location location) {
        cancelForecastRequest();
        currentForecast = null;
        dashboardVisible = true;
        updateBackground(ZonedDateTime.now(selectedLocationZone));

        Button backButton = new Button("Back");
        backButton.setStyle("-fx-font-size: 14px; -fx-text-fill: white; "
                + "-fx-background-color: rgba(255,255,255,0.18); -fx-background-radius: 8px; "
                + "-fx-padding: 9px 18px;");
        backButton.setOnAction(event -> showLocationSearch());

        Label locationLabel = new Label(location.toString());
        locationLabel.setStyle("-fx-font-size: 24px; -fx-font-weight: bold; -fx-text-fill: white;");
        ComboBox<TemperatureUnit> unitSelector = new ComboBox<>();
        unitSelector.getItems().setAll(TemperatureUnit.values());
        unitSelector.setValue(selectedTemperatureUnit);
        unitSelector.setButtonCell(createTemperatureUnitCell(Color.WHITE));
        unitSelector.setCellFactory(listView -> createTemperatureUnitCell(Color.BLACK));
        unitSelector.setStyle("-fx-font-size: 14px; -fx-mark-color: white; "
                + "-fx-background-color: rgba(255,255,255,0.2); "
                + "-fx-background-radius: 8px; -fx-border-radius: 8px; "
                + "-fx-border-color: rgba(255,255,255,0.35);");
        unitSelector.setOnAction(event -> {
            selectedTemperatureUnit = unitSelector.getValue();
            if (currentForecast != null) {
                updateCurrentWeatherPanel(currentForecast.getCurrentWeather());
                updateDailyForecastPanel(currentForecast.getDailyForecasts());
                if (selectedDailyForecast != null) {
                    showHourlyForecast(selectedDailyForecast);
                }
            }
        });

        HBox locationBar = new HBox(16, locationLabel, unitSelector);
        locationBar.setAlignment(Pos.CENTER_LEFT);
        locationBar.setStyle("-fx-background-color: rgba(255,255,255,0.12); "
                + "-fx-background-radius: 18px; -fx-padding: 12px 16px;");
        Region spacer = new Region();
        HBox topBar = new HBox(locationBar, spacer, backButton);
        HBox.setHgrow(spacer, Priority.ALWAYS);
        topBar.setAlignment(Pos.CENTER_LEFT);

        dashboardStatusLabel = new Label("Loading current weather...");
        dashboardStatusLabel.setStyle("-fx-font-size: 14px; -fx-text-fill: white;");

        currentTimeLabel = new Label();
        currentTimeLabel.setStyle("-fx-font-size: 18px; -fx-font-weight: bold; -fx-text-fill: white;");
        startLocationClock();
        currentWeatherIconView = new ImageView();
        currentWeatherIconView.setFitWidth(120);
        currentWeatherIconView.setFitHeight(120);
        currentWeatherIconView.setPreserveRatio(true);
        currentWeatherIconView.setSmooth(true);
        currentTemperatureLabel = new Label();
        currentTemperatureLabel.setStyle("-fx-font-size: 34px; -fx-text-fill: white;");
        dogImageView = new ImageView();
        dogImageView.setFitWidth(165);
        dogImageView.setFitHeight(165);
        dogImageView.setPreserveRatio(true);
        dogImageView.setSmooth(true);
        currentWeatherDescriptionLabel = new Label();
        currentWeatherDescriptionLabel.setStyle("-fx-font-size: 16px; -fx-text-fill: white;");

        VBox currentWeatherPanel = new VBox(4, currentTimeLabel, currentWeatherIconView,
                currentWeatherDescriptionLabel, currentTemperatureLabel, dogImageView);
        currentWeatherPanel.setAlignment(Pos.CENTER);
        currentWeatherPanel.setPadding(new Insets(10));
        currentWeatherPanel.setPrefWidth(250);
        currentWeatherPanel.setMinWidth(250);
        currentWeatherPanel.setMaxWidth(250);
        currentWeatherPanel.setStyle("-fx-background-color: rgba(255,255,255,0.12); "
                + "-fx-background-radius: 18px;");
        dailyForecastTitle = new Label("7-Day Forecast");
        dailyForecastTitle.setStyle("-fx-font-size: 20px; -fx-font-weight: bold; -fx-text-fill: white;");
        dailyForecastTitle.setMaxWidth(Double.MAX_VALUE);
        dailyForecastTitle.setAlignment(Pos.CENTER);
        dailyForecastCards = new HBox(8);
        dailyForecastCards.setFillHeight(true);
        dailyForecastCards.setPadding(new Insets(4));
        dailyForecastScrollPane = new ScrollPane(dailyForecastCards);
        dailyForecastScrollPane.setFitToHeight(true);
        dailyForecastScrollPane.setHbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        dailyForecastScrollPane.setVbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        dailyForecastScrollPane.setStyle("-fx-background-color: transparent; -fx-background: transparent;");
        VBox.setVgrow(dailyForecastScrollPane, Priority.ALWAYS);

        dailyForecastPanel = new VBox(8, dailyForecastTitle, dailyForecastScrollPane);
        dailyForecastPanel.setPadding(new Insets(16));
        dailyForecastPanel.setMinWidth(0);
        dailyForecastPanel.setStyle("-fx-background-color: rgba(255,255,255,0.12); "
                + "-fx-background-radius: 18px;");
        HBox forecastLayout = new HBox(24, currentWeatherPanel, dailyForecastPanel);
        HBox.setHgrow(currentWeatherPanel, Priority.NEVER);
        HBox.setHgrow(dailyForecastPanel, Priority.ALWAYS);
        VBox.setVgrow(forecastLayout, Priority.ALWAYS);

        VBox dashboardContent = new VBox(22, topBar, dashboardStatusLabel, forecastLayout);
        dashboardContent.setAlignment(Pos.TOP_LEFT);
        dashboardContent.setPadding(new Insets(32));
        root.setCenter(dashboardContent);
        selectedDailyForecast = null;
        requestForecast(location);
    }

    private ListCell<TemperatureUnit> createTemperatureUnitCell(Color textColor) {
        return new ListCell<TemperatureUnit>() {
            @Override
            protected void updateItem(TemperatureUnit unit, boolean empty) {
                super.updateItem(unit, empty);
                setText(empty || unit == null ? null : "°" + unit.getSymbol());
                setTextFill(textColor);
                setStyle("-fx-background-color: rgba(255,255,255,0.2);");
            }
        };
    }

    private void requestForecast(Location location) {
        int requestGeneration = ++forecastRequestGeneration;
        dashboardStatusLabel.setManaged(true);
        dashboardStatusLabel.setText("Loading current weather...");

        Task<WeatherForecast> forecastTask = new Task<WeatherForecast>() {
            @Override
            protected WeatherForecast call() throws Exception {
                return weatherService.fetchForecast(location);
            }
        };
        activeForecastTask = forecastTask;
        forecastTask.setOnSucceeded(event -> {
            if (requestGeneration != forecastRequestGeneration || !dashboardVisible) {
                return;
            }
            currentForecast = forecastTask.getValue();
            updateCurrentWeatherPanel(currentForecast.getCurrentWeather());
            updateDailyForecastPanel(currentForecast.getDailyForecasts());
            dashboardStatusLabel.setText("");
            dashboardStatusLabel.setManaged(false);
            activeForecastTask = null;
        });
        forecastTask.setOnFailed(event -> {
            if (requestGeneration == forecastRequestGeneration && dashboardVisible) {
                dashboardStatusLabel.setText("Unable to load current weather: "
                        + forecastTask.getException().getMessage());
                activeForecastTask = null;
            }
        });
        searchExecutor.execute(forecastTask);
    }

    private void updateCurrentWeatherPanel(CurrentWeather currentWeather) {
        ZonedDateTime locationTime = ZonedDateTime.now(selectedLocationZone);
        updateLocationClock();
        currentWeatherDescriptionLabel.setText(
                weatherDescriptionMapper.getDescription(currentWeather.getCondition()));
        currentWeatherIconView.setImage(loadDashboardImage(
                getWeatherIconFileName(currentWeather.getCondition(),
                        !timeBasedGreeting.isEvening(locationTime))));

        double celsiusTemperature = currentWeather.getTemperature();
        currentTemperatureLabel.setText(formatTemperature(celsiusTemperature));

        dogImageView.setImage(loadDashboardImage(
                celsiusTemperature >= 10.0 ? "dog.png" : "dog-cold.png"));
    }

    private void updateDailyForecastPanel(List<DailyForecast> dailyForecasts) {
        dailyForecastCards.getChildren().clear();
        for (DailyForecast dailyForecast : dailyForecasts) {
            Label dateLabel = new Label(dailyForecast.getDate().format(FORECAST_DATE_FORMAT));
            dateLabel.setStyle("-fx-font-size: 17px; -fx-font-weight: bold; -fx-text-fill: white;");

            ImageView conditionIcon = new ImageView(loadDashboardImage(
                    getWeatherIconFileName(dailyForecast.getCondition(), true)));
            conditionIcon.setFitWidth(90);
            conditionIcon.setFitHeight(90);
            conditionIcon.setPreserveRatio(true);
            conditionIcon.setSmooth(true);

            Label conditionLabel = new Label(
                    weatherDescriptionMapper.getDescription(dailyForecast.getCondition()));
            conditionLabel.setStyle("-fx-font-size: 14px; -fx-text-fill: white;");
            Label highLabel = new Label("High: " + formatTemperature(dailyForecast.getHighTemperature()));
            Label lowLabel = new Label("Low: " + formatTemperature(dailyForecast.getLowTemperature()));
            Label precipitationLabel = new Label(
                    "Precipitation: " + dailyForecast.getPrecipitationProbability() + "%");
            highLabel.setStyle("-fx-font-size: 14px; -fx-text-fill: white;");
            lowLabel.setStyle("-fx-font-size: 14px; -fx-text-fill: white;");
            precipitationLabel.setStyle("-fx-font-size: 14px; -fx-text-fill: white;");

            VBox forecastCard = new VBox(6, dateLabel, conditionIcon, conditionLabel,
                    highLabel, lowLabel, precipitationLabel);
            forecastCard.setAlignment(Pos.CENTER);
            forecastCard.setMaxWidth(Double.MAX_VALUE);
            forecastCard.setMaxHeight(Double.MAX_VALUE);

            Button forecastButton = new Button();
            forecastButton.setGraphic(forecastCard);
            forecastButton.setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
            forecastButton.setAlignment(Pos.CENTER);
            forecastButton.setPrefWidth(160);
            forecastButton.setMinWidth(160);
            forecastButton.setMaxWidth(160);
            forecastButton.setMaxHeight(Double.MAX_VALUE);
            forecastButton.setStyle("-fx-background-color: rgba(255,255,255,0.12); "
                    + "-fx-background-radius: 12px; -fx-padding: 10px;");
            forecastButton.setOnAction(event -> showHourlyForecast(dailyForecast));
            dailyForecastCards.getChildren().add(forecastButton);
        }
    }

    private void showHourlyForecast(DailyForecast dailyForecast) {
        selectedDailyForecast = dailyForecast;

        Label hourlyForecastTitle = new Label(
                dailyForecast.getDate().format(FORECAST_DATE_FORMAT) + " Hourly Forecast");
        hourlyForecastTitle.setStyle("-fx-font-size: 20px; -fx-font-weight: bold; -fx-text-fill: white;");
        hourlyForecastTitle.setMaxWidth(Double.MAX_VALUE);
        hourlyForecastTitle.setAlignment(Pos.CENTER);

        VBox hourlyCharts = createHourlyForecastCharts(dailyForecast);
        VBox.setVgrow(hourlyCharts, Priority.ALWAYS);

        Button backButton = new Button("Back to 7-Day Forecast");
        backButton.setStyle("-fx-font-size: 14px; -fx-text-fill: white; "
                + "-fx-background-color: rgba(255,255,255,0.18); -fx-background-radius: 8px; "
                + "-fx-padding: 9px 18px;");
        backButton.setOnAction(event -> showSevenDayForecast());

        HBox backButtonRow = new HBox(backButton);
        backButtonRow.setAlignment(Pos.CENTER);
        backButtonRow.setMaxWidth(Double.MAX_VALUE);
        dailyForecastPanel.getChildren().setAll(hourlyForecastTitle, hourlyCharts, backButtonRow);
    }

    private void showSevenDayForecast() {
        selectedDailyForecast = null;
        dailyForecastPanel.getChildren().setAll(dailyForecastTitle, dailyForecastScrollPane);
    }

    private VBox createHourlyForecastCharts(DailyForecast dailyForecast) {
        NumberAxis temperatureTimeAxis = createHourlyTimeAxis();
        NumberAxis temperatureAxis = new NumberAxis();
        temperatureAxis.setLabel("Temperature (°" + selectedTemperatureUnit.getSymbol() + ")");
        LineChart<Number, Number> temperatureChart =
                new LineChart<>(temperatureTimeAxis, temperatureAxis);
        temperatureChart.getStyleClass().add("hourly-forecast-chart");
        temperatureChart.setTitle("Temperature");
        temperatureChart.setLegendVisible(false);
        temperatureChart.setAnimated(false);
        temperatureChart.setCreateSymbols(false);

        XYChart.Series<Number, Number> temperatureSeries = new XYChart.Series<>();
        for (HourlyForecast hourlyForecast : dailyForecast.getHourlyForecasts()) {
            double hour = hourlyForecast.getTime().getHour()
                    + hourlyForecast.getTime().getMinute() / 60.0;
            double temperature = selectedTemperatureUnit == TemperatureUnit.FAHRENHEIT
                    ? temperatureConverter.toFahrenheit(hourlyForecast.getTemperature())
                    : hourlyForecast.getTemperature();
            temperatureSeries.getData().add(new XYChart.Data<>(hour, temperature));
        }
        temperatureChart.getData().add(temperatureSeries);

        NumberAxis precipitationTimeAxis = createHourlyTimeAxis();
        NumberAxis precipitationAxis = new NumberAxis(0, 100, 20);
        precipitationAxis.setLabel("Probability (%)");
        LineChart<Number, Number> precipitationChart =
                new LineChart<>(precipitationTimeAxis, precipitationAxis);
        precipitationChart.getStyleClass().add("hourly-forecast-chart");
        precipitationChart.setTitle("Precipitation");
        precipitationChart.setLegendVisible(false);
        precipitationChart.setAnimated(false);
        precipitationChart.setCreateSymbols(false);

        XYChart.Series<Number, Number> precipitationSeries = new XYChart.Series<>();
        for (HourlyForecast hourlyForecast : dailyForecast.getHourlyForecasts()) {
            double hour = hourlyForecast.getTime().getHour()
                    + hourlyForecast.getTime().getMinute() / 60.0;
            precipitationSeries.getData().add(new XYChart.Data<>(
                    hour, hourlyForecast.getPrecipitationProbability()));
        }
        precipitationChart.getData().add(precipitationSeries);

        VBox charts = new VBox(4, temperatureChart, precipitationChart);
        VBox.setVgrow(temperatureChart, Priority.ALWAYS);
        VBox.setVgrow(precipitationChart, Priority.ALWAYS);
        return charts;
    }

    private NumberAxis createHourlyTimeAxis() {
        NumberAxis timeAxis = new NumberAxis(0, 24, 3);
        timeAxis.setLabel("Time (AM/PM)");
        timeAxis.setAutoRanging(false);
        timeAxis.setTickLabelFormatter(new StringConverter<Number>() {
            @Override
            public String toString(Number hour) {
                int hourOfDay = hour.intValue() % 24;
                if (hourOfDay == 0) {
                    return "12 AM";
                }
                if (hourOfDay < 12) {
                    return hourOfDay + " AM";
                }
                if (hourOfDay == 12) {
                    return "12 PM";
                }
                return (hourOfDay - 12) + " PM";
            }

            @Override
            public Number fromString(String value) {
                String[] parts = value.trim().toUpperCase(Locale.ROOT).split("\\s+");
                int hour = Integer.parseInt(parts[0]);
                if ("AM".equals(parts[1])) {
                    return hour == 12 ? 0 : hour;
                }
                return hour == 12 ? 12 : hour + 12;
            }
        });
        return timeAxis;
    }

    private String formatTemperature(double celsiusTemperature) {
        double displayTemperature = selectedTemperatureUnit == TemperatureUnit.FAHRENHEIT
                ? temperatureConverter.toFahrenheit(celsiusTemperature)
                : celsiusTemperature;
        return Math.round(displayTemperature) + "°" + selectedTemperatureUnit.getSymbol();
    }

    private String getWeatherIconFileName(WeatherCondition condition, boolean isDaytime) {
        switch (condition) {
            case CLEAR:
                return isDaytime ? "clear-day.png" : "clear-night.png";
            case PARTLY_CLOUDY:
                return isDaytime ? "partly-cloudy-day.png" : "partly-cloudy-night.png";
            case CLOUDY:
                return "cloudy.png";
            case FOG:
                return "fog.png";
            case DRIZZLE:
                return "drizzle.png";
            case RAIN:
                return "rain.png";
            case SNOW:
                return "snow.png";
            case THUNDERSTORM:
                return "thunderstorm.png";
            default:
                throw new IllegalArgumentException("Unsupported weather condition: " + condition);
        }
    }

    private Image loadDashboardImage(String fileName) {
        var imageResource = App.class.getResource("/com/sarah/" + fileName);
        if (imageResource == null) {
            throw new IllegalStateException("Could not load dashboard image: " + fileName);
        }
        return new Image(imageResource.toExternalForm());
    }

    private void showLocationSearch() {
        stopLocationClock();
        cancelForecastRequest();
        dashboardVisible = false;
        currentForecast = null;
        root.setCenter(locationSearchContent);

        ZonedDateTime localTime = ZonedDateTime.now();
        greetingLabel.setText(timeBasedGreeting.getGreeting(localTime));
        updateBackground(localTime);
    }

    private void startLocationClock() {
        stopLocationClock();
        updateLocationClock();
        locationClockTimeline = new Timeline(
                new KeyFrame(Duration.seconds(1), event -> updateLocationClock()));
        locationClockTimeline.setCycleCount(Animation.INDEFINITE);
        locationClockTimeline.play();
    }

    private void updateLocationClock() {
        currentTimeLabel.setText(ZonedDateTime.now(selectedLocationZone).format(LOCATION_TIME_FORMAT));
    }

    private void stopLocationClock() {
        if (locationClockTimeline != null) {
            locationClockTimeline.stop();
            locationClockTimeline = null;
        }
    }

    private void cancelForecastRequest() {
        forecastRequestGeneration++;
        if (activeForecastTask != null) {
            activeForecastTask.cancel();
            activeForecastTask = null;
        }
    }

}
