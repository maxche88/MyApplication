package com.example.myapplication

import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.viewpager2.widget.ViewPager2
import com.google.android.material.tabs.TabLayout
import com.google.android.material.tabs.TabLayoutMediator

class MainActivity : AppCompatActivity() {

    private lateinit var tabLayout: TabLayout
    private lateinit var viewPager: ViewPager2
    private lateinit var adapter: ViewPagerAdapter

    private val socketManager = SocketManager.getInstance()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        // Заглушка авторизации
        checkUserAuthentication()

        // Настройка вкладок
        setupTabs()
    }

    private fun checkUserAuthentication() {
        // ЗАГЛУШКА - позже будет реальный запрос к серверу
        val isAuthorized = true

        if (!isAuthorized) {
            Toast.makeText(this, "Требуется авторизация", Toast.LENGTH_LONG).show()
        }
    }

    private fun setupTabs() {
        tabLayout = findViewById(R.id.tabLayout)
        viewPager = findViewById(R.id.viewPager)

        adapter = ViewPagerAdapter(this)
        viewPager.adapter = adapter

        TabLayoutMediator(tabLayout, viewPager) { tab, position ->
            tab.text = adapter.getTitle(position)
        }.attach()

        viewPager.currentItem = 0
    }

    override fun onDestroy() {
        super.onDestroy()
        // Очищаем SocketManager при закрытии приложения
        socketManager.cleanup()
    }
}